/*
 * Mimi v0.2-beta su — client.
 *
 * Usage: su [-c COMMAND] [command...]
 *
 * Connects to /dev/socket/rootd.sock, sends one rootd_request together with
 * stdin/stdout/stderr as SCM_RIGHTS, waits for rootd_response.
 * DENY => print reason and exit 126. ALLOW => daemon already ran the command
 * and returned its exit code; we just exit with it.
 *
 * TODO(later): --/USER parsing, pty, signal forwarding.
 */

#define _GNU_SOURCE
#include <errno.h>
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/socket.h>
#include <sys/types.h>
#include <sys/uio.h>
#include <sys/un.h>
#include <unistd.h>

#include "common.h"

static void usage(void)
{
    fprintf(stderr, "usage: su [-c COMMAND] [command...]\n");
}

int main(int argc, char **argv)
{
    struct rootd_request req;
    struct rootd_response resp;
    struct sockaddr_un addr;
    struct iovec iov;
    struct msghdr msg;
    union {
        struct cmsghdr align;
        char buf[CMSG_SPACE(sizeof(int) * 3)];
    } cbuf;
    struct cmsghdr *c;
    int fds[3];
    ssize_t n;
    int s;
    int cmd_argc = 0;
    char **cmd_argv = NULL;
    size_t len = 0;
    int i;

    memset(&req, 0, sizeof req);
    req.uid = (int32_t)getuid();
    req.target_uid = 0;

    if (argc <= 1) {
        snprintf(req.cmd, sizeof req.cmd, "sh");
    } else if (strcmp(argv[1], "-c") == 0) {
        if (argc < 3) {
            usage();
            return 2;
        }
        cmd_argc = argc - 2;
        cmd_argv = &argv[2];
    } else {
        cmd_argc = argc - 1;
        cmd_argv = &argv[1];
    }

    if (cmd_argc > 0) {
        for (i = 0; i < cmd_argc; i++) {
            size_t l = strlen(cmd_argv[i]);
            size_t need = l + (i ? 1 : 0);

            if (len + need >= sizeof req.cmd) {
                /* Never send a silently truncated command. */
                fprintf(stderr, "su: command too long (max %zu)\n",
                        sizeof req.cmd - 1);
                return 2;
            }
            if (i)
                req.cmd[len++] = ' ';
            memcpy(req.cmd + len, cmd_argv[i], l);
            len += l;
        }
        req.cmd[len] = '\0';
    }

    s = socket(AF_UNIX, SOCK_SEQPACKET | SOCK_CLOEXEC, 0);
    if (s < 0) {
        perror("su: socket");
        return 2;
    }

    memset(&addr, 0, sizeof addr);
    addr.sun_family = AF_UNIX;
    if (strlen(ROOTD_SOCKET_PATH) >= sizeof addr.sun_path) {
        fprintf(stderr, "su: socket path too long\n");
        close(s);
        return 2;
    }
    strcpy(addr.sun_path, ROOTD_SOCKET_PATH);

    if (connect(s, (struct sockaddr *)&addr, sizeof addr) < 0) {
        fprintf(stderr, "su: connect %s: %s\n", ROOTD_SOCKET_PATH,
                strerror(errno));
        close(s);
        return 2;
    }

    fds[0] = STDIN_FILENO;
    fds[1] = STDOUT_FILENO;
    fds[2] = STDERR_FILENO;

    memset(&msg, 0, sizeof msg);
    memset(&cbuf, 0, sizeof cbuf);
    iov.iov_base = &req;
    iov.iov_len = sizeof req;
    msg.msg_iov = &iov;
    msg.msg_iovlen = 1;
    msg.msg_control = cbuf.buf;
    msg.msg_controllen = sizeof cbuf.buf;
    c = CMSG_FIRSTHDR(&msg);
    c->cmsg_level = SOL_SOCKET;
    c->cmsg_type = SCM_RIGHTS;
    c->cmsg_len = CMSG_LEN(sizeof fds);
    memcpy(CMSG_DATA(c), fds, sizeof fds);

    n = sendmsg(s, &msg, 0);
    if (n != (ssize_t)sizeof req) {
        fprintf(stderr, "su: send request: %s\n",
                n < 0 ? strerror(errno) : "short send");
        close(s);
        return 2;
    }

    memset(&resp, 0, sizeof resp);
    do {
        n = recv(s, &resp, sizeof resp, 0);
    } while (n < 0 && errno == EINTR);
    close(s);

    if (n != (ssize_t)sizeof resp) {
        fprintf(stderr, "su: bad response size %zd (want %zu)\n",
                n, sizeof resp);
        return 2;
    }

    if (resp.decision == DECISION_DENY) {
        fprintf(stderr, "su: denied (exit_code=%d)\n", resp.exit_code);
        return resp.exit_code ? resp.exit_code : EXIT_DENIED;
    }
    if (resp.decision == DECISION_ALLOW)
        return resp.exit_code;

    fprintf(stderr, "su: unknown decision %d\n", resp.decision);
    return 2;
}
