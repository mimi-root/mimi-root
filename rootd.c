/*
 * Mimi v0.2-beta rootd — KernelSU/Magisk module daemon.
 *
 * Socket: /dev/socket/rootd.sock, SOCK_SEQPACKET.
 * Request: one fixed rootd_request + optional SCM_RIGHTS fds (stdin/out/err).
 * Identity: SO_PEERCRED + /proc/<pid>/stat field 22 (starttime).
 *
 * Mode file (ROOTD_MODE_PATH):
 *   "deny"      -> deny.so is consulted for logging, result is always DENY
 *   "allowlist" -> allowlist.so grants access by package name; anything else DENY
 * Missing/unknown mode, missing plugin or malformed request => DENY.
 *
 * On ALLOW the daemon forks, runs "/system/bin/sh -c <cmd>" as root with the
 * client-supplied fds as 0/1/2, waits for it, and returns its exit code.
 *
 * TODO(later): SELinux labels, signal forwarding, fd whitelist/validation,
 *              timeouts for long-running commands, manager UI channel.
 */

#define _GNU_SOURCE
#include <dlfcn.h>
#include <errno.h>
#include <fcntl.h>
#include <signal.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/file.h>
#include <sys/socket.h>
#include <sys/stat.h>
#include <sys/time.h>
#include <sys/types.h>
#include <sys/uio.h>
#include <sys/un.h>
#include <sys/wait.h>
#include <unistd.h>

#include "common.h"
#include "plugin.h"

static volatile sig_atomic_t g_stop = 0;
static void *g_deny_handle = NULL;
static void *g_allow_handle = NULL;
static rootd_plugin_decide_fn g_deny_fn = NULL;
static rootd_plugin_decide_fn g_allow_fn = NULL;

static const char *env_or(const char *name, const char *def)
{
    const char *v = getenv(name);

    return (v && *v) ? v : def;
}

static void on_signal(int sig)
{
    (void)sig;
    g_stop = 1;
}

/* Reap finished per-connection workers. waitpid is async-signal-safe. */
static void on_sigchld(int sig)
{
    (void)sig;
    while (waitpid(-1, NULL, WNOHANG) > 0)
        ;
}

static void install_signal(int sig, void (*fn)(int))
{
    struct sigaction sa;

    memset(&sa, 0, sizeof sa);
    sa.sa_handler = fn;
    sigemptyset(&sa.sa_mask);
    sa.sa_flags = 0; /* no SA_RESTART: accept() returns EINTR */
    sigaction(sig, &sa, NULL);
}

/*
 * starttime is field 22 of /proc/<pid>/stat. Field 2 (comm) may contain
 * spaces and parentheses, so tokenize only after the last ')'.
 */
static int read_starttime(pid_t pid, unsigned long long *out)
{
    char path[64];
    char buf[1024];
    int fd;
    ssize_t n;
    char *p;
    char *save = NULL;
    char *tok;
    int field = 2; /* next token is field 3 (state) */

    snprintf(path, sizeof path, "/proc/%d/stat", (int)pid);
    fd = open(path, O_RDONLY | O_CLOEXEC);
    if (fd < 0)
        return -1;
    n = read(fd, buf, sizeof buf - 1);
    close(fd);
    if (n <= 0)
        return -1;
    buf[n] = '\0';

    p = strrchr(buf, ')');
    if (!p)
        return -1;
    p++;
    for (tok = strtok_r(p, " \t", &save); tok;
         tok = strtok_r(NULL, " \t", &save)) {
        field++;
        if (field == 22) {
            *out = strtoull(tok, NULL, 10);
            return 0;
        }
    }
    return -1;
}

static void *load_plugin(const char *env_name, const char *def_path,
                         rootd_plugin_decide_fn *fn_out)
{
    const char *path = env_or(env_name, def_path);
    void *h;
    void *sym;

    h = dlopen(path, RTLD_NOW | RTLD_LOCAL);
    if (!h) {
        fprintf(stderr, "[rootd] plugin load failed (%s): %s\n", path, dlerror());
        return NULL;
    }
    sym = dlsym(h, ROOTD_PLUGIN_ENTRY);
    if (!sym) {
        fprintf(stderr, "[rootd] %s has no %s\n", path, ROOTD_PLUGIN_ENTRY);
        dlclose(h);
        return NULL;
    }
    memcpy(fn_out, &sym, sizeof sym);
    fprintf(stderr, "[rootd] plugin loaded: %s\n", path);
    return h;
}

/* Read mode file. Unknown/missing => "deny". */
static void read_mode(char *out, size_t cap)
{
    const char *path = env_or("ROOTD_MODE_PATH", ROOTD_MODE_PATH);
    int fd;
    ssize_t n;
    char buf[64];

    snprintf(out, cap, "%s", ROOTD_MODE_DENY);
    fd = open(path, O_RDONLY | O_CLOEXEC);
    if (fd < 0)
        return;
    n = read(fd, buf, sizeof buf - 1);
    close(fd);
    if (n <= 0)
        return;
    buf[n] = '\0';

    while (n > 0 && (buf[n - 1] == '\n' || buf[n - 1] == '\r' ||
                     buf[n - 1] == ' ' || buf[n - 1] == '\t'))
        buf[--n] = '\0';
    if (n == 0)
        return;
    if (strcmp(buf, ROOTD_MODE_ALLOWLIST) == 0)
        snprintf(out, cap, "%s", ROOTD_MODE_ALLOWLIST);
}

/*
 * Decide. Returns 1 for ALLOW, 0 for DENY. exit_code is only meaningful on
 * ALLOW (unused on deny: caller always sends EXIT_DENIED).
 */
static int decide(const struct ucred *cred, unsigned long long starttime,
                  int have_starttime, const struct rootd_request *req,
                  int *exit_code)
{
    char mode[32];
    struct rootd_plugin_request preq;
    struct rootd_plugin_decision dec;

    read_mode(mode, sizeof mode);

    memset(&preq, 0, sizeof preq);
    preq.uid = (int32_t)cred->uid;
    preq.gid = (int32_t)cred->gid;
    preq.pid = (int32_t)cred->pid;
    preq.target_uid = req->target_uid;
    preq.starttime = have_starttime ? (uint64_t)starttime : 0;
    memcpy(preq.cmd, req->cmd, sizeof preq.cmd);
    preq.cmd[sizeof preq.cmd - 1] = '\0';

    if (strcmp(mode, ROOTD_MODE_ALLOWLIST) == 0) {
        if (!g_allow_fn)
            return 0;
        memset(&dec, 0, sizeof dec);
        dec = g_allow_fn(&preq);
        if (dec.decision == ROOTD_PLUGIN_ALLOW) {
            *exit_code = dec.exit_code;
            return 1;
        }
        return 0;
    }

    /* Deny mode: let the deny plugin observe the request, but force DENY. */
    if (g_deny_fn) {
        dec = g_deny_fn(&preq);
        if (dec.decision != ROOTD_PLUGIN_DENY)
            fprintf(stderr, "[rootd] deny plugin returned %d; force DENY\n",
                    dec.decision);
    }
    return 0;
}

static int recv_request(int fd, struct rootd_request *req, int *fds, int max_fds,
                        int *nfds)
{
    struct iovec iov;
    /* union keeps cmsg buffer properly aligned for struct cmsghdr */
    union {
        struct cmsghdr align;
        char buf[CMSG_SPACE(sizeof(int) * 8)];
    } cbuf;
    struct msghdr msg;
    ssize_t n;
    struct cmsghdr *c;

    memset(req, 0, sizeof *req);
    memset(&msg, 0, sizeof msg);
    memset(&cbuf, 0, sizeof cbuf);
    iov.iov_base = req;
    iov.iov_len = sizeof *req;
    msg.msg_iov = &iov;
    msg.msg_iovlen = 1;
    msg.msg_control = cbuf.buf;
    msg.msg_controllen = sizeof cbuf.buf;

    *nfds = 0;
    n = recvmsg(fd, &msg, 0);
    if (n < 0)
        return -1;

    for (c = CMSG_FIRSTHDR(&msg); c; c = CMSG_NXTHDR(&msg, c)) {
        if (c->cmsg_level == SOL_SOCKET && c->cmsg_type == SCM_RIGHTS) {
            int cnt = (int)((c->cmsg_len - CMSG_LEN(0)) / sizeof(int));
            int *p = (int *)CMSG_DATA(c);
            int i;

            for (i = 0; i < cnt; i++) {
                if (*nfds < max_fds)
                    fds[(*nfds)++] = p[i];
                else
                    close(p[i]);
            }
        }
    }

    if (msg.msg_flags & MSG_TRUNC)
        return -1;
    if (n != (ssize_t)sizeof *req)
        return -1;
    return 0;
}

static void close_fds(int *fds, int n)
{
    int i;

    for (i = 0; i < n; i++)
        if (fds[i] >= 0)
            close(fds[i]);
}

/* Run cmd as root with fds[0..2] as stdio. Returns exit code. */
static int run_command(const char *cmd, int *fds, int nfds)
{
    pid_t pid;
    int status;
    int i;

    pid = fork();
    if (pid < 0)
        return -1;

    if (pid == 0) {
        setsid();
        /* Daemon already runs as root; the child inherits root credentials. */
        if (dup2(fds[0], STDIN_FILENO) < 0 ||
            dup2(fds[1], STDOUT_FILENO) < 0 ||
            dup2(fds[2], STDERR_FILENO) < 0)
            _exit(127);
        for (i = 0; i < nfds; i++)
            if (fds[i] > 2)
                close(fds[i]);
        execl("/system/bin/sh", "sh", "-c", cmd, (char *)NULL);
        _exit(127);
    }

    while (waitpid(pid, &status, 0) < 0) {
        if (errno != EINTR)
            return -1;
    }
    if (WIFEXITED(status))
        return WEXITSTATUS(status);
    if (WIFSIGNALED(status))
        return 128 + WTERMSIG(status);
    return 1;
}

static void handle_client(int cfd)
{
    struct ucred cred;
    socklen_t cred_len = sizeof cred;
    struct rootd_request req;
    struct rootd_response resp;
    struct timeval tv;
    int fds[8];
    int nfds = 0;
    unsigned long long starttime = 0;
    int have_starttime;
    int exit_code = EXIT_DENIED;
    int allow;

    if (getsockopt(cfd, SOL_SOCKET, SO_PEERCRED, &cred, &cred_len) < 0) {
        fprintf(stderr, "[rootd] SO_PEERCRED failed: %s\n", strerror(errno));
        close(cfd);
        return;
    }

    have_starttime = read_starttime(cred.pid, &starttime) == 0;

    tv.tv_sec = 5;
    tv.tv_usec = 0;
    setsockopt(cfd, SOL_SOCKET, SO_RCVTIMEO, &tv, sizeof tv);

    if (recv_request(cfd, &req, fds, 8, &nfds) != 0) {
        fprintf(stderr, "[rootd] malformed request from uid=%d pid=%d\n",
                (int)cred.uid, (int)cred.pid);
        resp.decision = DECISION_DENY;
        resp.exit_code = EXIT_DENIED;
        (void)send(cfd, &resp, sizeof resp, 0);
        close_fds(fds, nfds);
        close(cfd);
        return;
    }

    req.cmd[sizeof req.cmd - 1] = '\0';
    (void)req.uid; /* untrusted; identity comes from SO_PEERCRED */

    allow = decide(&cred, starttime, have_starttime, &req, &exit_code);
    if (allow && nfds < 3)
        allow = 0; /* no stdio fds -> cannot run the command: fail-closed */

    fprintf(stderr,
            "[rootd] uid=%d gid=%d pid=%d starttime=%llu%s target=%d "
            "cmd=\"%s\" -> %s\n",
            (int)cred.uid, (int)cred.gid, (int)cred.pid, starttime,
            have_starttime ? "" : " (unreadable)", req.target_uid, req.cmd,
            allow ? "ALLOW" : "DENY");

    if (!allow) {
        resp.decision = DECISION_DENY;
        resp.exit_code = EXIT_DENIED;
        (void)send(cfd, &resp, sizeof resp, 0);
        close_fds(fds, nfds);
        close(cfd);
        return;
    }

    resp.decision = DECISION_ALLOW;
    resp.exit_code = run_command(req.cmd, fds, nfds);
    if (resp.exit_code < 0) {
        resp.decision = DECISION_DENY;
        resp.exit_code = EXIT_DENIED;
    }
    close_fds(fds, nfds);
    (void)send(cfd, &resp, sizeof resp, 0);
    close(cfd);
}

int main(int argc, char **argv)
{
    const char *path = ROOTD_SOCKET_PATH;
    struct sockaddr_un addr;
    int s;
    int lockfd;
    char lockpath[300];

    if (argc > 1)
        path = argv[1];

    /*
     * Single-instance guard. rootd.rc and service.sh can both try to start
     * the daemon; only the holder of the lock may bind the socket.
     */
    snprintf(lockpath, sizeof lockpath, "%s.lock", path);
    lockfd = open(lockpath, O_CREAT | O_RDWR | O_CLOEXEC | O_NOFOLLOW, 0600);
    if (lockfd < 0) {
        perror("rootd: lock");
        return 1;
    }
    if (flock(lockfd, LOCK_EX | LOCK_NB) < 0) {
        fprintf(stderr, "rootd: already running (%s)\n", lockpath);
        close(lockfd);
        return 0;
    }

    g_deny_handle = load_plugin("ROOTD_DENY_SO", ROOTD_DENY_SO, &g_deny_fn);
    g_allow_handle = load_plugin("ROOTD_ALLOWLIST_SO", ROOTD_ALLOWLIST_SO,
                                 &g_allow_fn);

    s = socket(AF_UNIX, SOCK_SEQPACKET | SOCK_CLOEXEC, 0);
    if (s < 0) {
        perror("rootd: socket");
        return 1;
    }

    memset(&addr, 0, sizeof addr);
    addr.sun_family = AF_UNIX;
    if (strlen(path) >= sizeof addr.sun_path) {
        fprintf(stderr, "rootd: socket path too long\n");
        close(s);
        return 1;
    }
    strcpy(addr.sun_path, path);

    unlink(path);
    if (bind(s, (struct sockaddr *)&addr, sizeof addr) < 0) {
        perror("rootd: bind");
        close(s);
        return 1;
    }
    /*
     * App clients (arbitrary uids) must be able to connect, so the socket is
     * world-writable. Access control is SO_PEERCRED + allowlist in the daemon,
     * never the file mode.
     */
    if (chmod(path, 0666) < 0) {
        perror("rootd: chmod");
        close(s);
        unlink(path);
        return 1;
    }
    if (listen(s, 16) < 0) {
        perror("rootd: listen");
        close(s);
        unlink(path);
        return 1;
    }

    install_signal(SIGINT, on_signal);
    install_signal(SIGTERM, on_signal);
    install_signal(SIGCHLD, on_sigchld);
    install_signal(SIGPIPE, SIG_IGN);

    fprintf(stderr, "[rootd] listening on %s (uid=%d pid=%d)\n",
            path, (int)getuid(), (int)getpid());

    while (!g_stop) {
        int cfd = accept4(s, NULL, NULL, SOCK_CLOEXEC);

        if (cfd < 0) {
            if (errno == EINTR)
                continue;
            if (g_stop)
                break;
            perror("rootd: accept");
            continue;
        }

        /* One worker per connection so a long-running su cannot block others. */
        {
            pid_t pid = fork();

            if (pid == 0) {
                close(s);
                close(lockfd);
                /* Workers must reap their own command child normally. */
                install_signal(SIGCHLD, SIG_DFL);
                handle_client(cfd);
                close(cfd);
                _exit(0);
            }
            if (pid < 0)
                perror("rootd: fork");
            close(cfd);
        }
    }

    close(s);
    unlink(path);
    close(lockfd);
    if (g_deny_handle)
        dlclose(g_deny_handle);
    if (g_allow_handle)
        dlclose(g_allow_handle);
    return 0;
}
