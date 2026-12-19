/*
 * allowlist.so — rootd plugin that grants access when the connecting uid
 * belongs to a package listed in ROOTD_ALLOWLIST_PATH (one per line).
 *
 * The uid comes from SO_PEERCRED, not from the client's request. Package
 * ownership is resolved from /data/system/packages.list (root-only).
 * Unreadable config/packages.list, malformed lines, no match => DENY.
 */

#define _GNU_SOURCE
#include <stdio.h>
#include <stdlib.h>
#include <string.h>
#include <sys/types.h>

#include "plugin.h"

static const char *env_or(const char *name, const char *def)
{
    const char *v = getenv(name);

    return (v && *v) ? v : def;
}

static void trim(char *s)
{
    size_t n;
    char *p = s;

    while (*p == ' ' || *p == '\t')
        p++;
    if (p != s)
        memmove(s, p, strlen(p) + 1);
    n = strlen(s);
    while (n > 0 && (s[n - 1] == ' ' || s[n - 1] == '\t' ||
                     s[n - 1] == '\r' || s[n - 1] == '\n'))
        s[--n] = '\0';
}

/* Does allowlist.conf contain exactly pkg? */
static int allowlist_contains(const char *pkg)
{
    const char *path = env_or("ROOTD_ALLOWLIST_PATH", ROOTD_ALLOWLIST_PATH);
    FILE *f;
    char line[256];

    f = fopen(path, "r");
    if (!f)
        return 0;
    while (fgets(line, sizeof line, f)) {
        trim(line);
        if (line[0] == '\0' || line[0] == '#')
            continue;
        if (strcmp(line, pkg) == 0) {
            fclose(f);
            return 1;
        }
    }
    fclose(f);
    return 0;
}

/* Return 1 if uid owns a package listed in allowlist.conf. */
static int uid_is_allowed(uid_t uid)
{
    const char *path = env_or("ROOTD_PACKAGES_LIST",
                              "/data/system/packages.list");
    FILE *f;
    char line[1024];
    char pkg[256];
    int id;

    f = fopen(path, "r");
    if (!f)
        return 0;
    while (fgets(line, sizeof line, f)) {
        pkg[0] = '\0';
        id = -1;
        if (sscanf(line, "%255s %d", pkg, &id) != 2)
            continue;
        if (id < 0 || (uid_t)id != uid)
            continue;
        if (allowlist_contains(pkg)) {
            fclose(f);
            return 1;
        }
    }
    fclose(f);
    return 0;
}

struct rootd_plugin_decision rootd_plugin_decide(
    const struct rootd_plugin_request *req)
{
    struct rootd_plugin_decision d;
    uid_t uid;

    d.decision = ROOTD_PLUGIN_DENY;
    d.exit_code = EXIT_DENIED;

    if (!req)
        return d;
    /* uid 0 / shell generally do not need this path; still check by uid. */
    uid = (uid_t)req->uid;
    if (uid_is_allowed(uid)) {
        d.decision = ROOTD_PLUGIN_ALLOW;
        d.exit_code = 0;
    }
    return d;
}
