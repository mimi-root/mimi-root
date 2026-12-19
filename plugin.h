#ifndef MIMI_PLUGIN_H
#define MIMI_PLUGIN_H

#include <stdint.h>

#include "common.h"

#ifndef ROOTD_ALLOWLIST_SO
#define ROOTD_ALLOWLIST_SO ROOTD_MODULE_DIR "/allowlist.so"
#endif
#ifndef ROOTD_DENY_SO
#define ROOTD_DENY_SO ROOTD_MODULE_DIR "/deny.so"
#endif
#ifndef ROOTD_MODE_PATH
#define ROOTD_MODE_PATH ROOTD_MODULE_DIR "/mode"
#endif
#ifndef ROOTD_ALLOWLIST_PATH
#define ROOTD_ALLOWLIST_PATH ROOTD_MODULE_DIR "/allowlist.conf"
#endif

#define ROOTD_MODE_DENY "deny"
#define ROOTD_MODE_ALLOWLIST "allowlist"

#define ROOTD_PLUGIN_ENTRY "rootd_plugin_decide"

#define ROOTD_PLUGIN_DENY 0
#define ROOTD_PLUGIN_ALLOW 1

struct rootd_plugin_request {
    int32_t uid;        /* from SO_PEERCRED */
    int32_t gid;        /* from SO_PEERCRED */
    int32_t pid;        /* from SO_PEERCRED */
    int32_t target_uid;
    uint64_t starttime; /* /proc/<pid>/stat field 22; 0 if unreadable */
    char cmd[ROOTD_MAX_CMD];
};

struct rootd_plugin_decision {
    int32_t decision;   /* ROOTD_PLUGIN_DENY or ROOTD_PLUGIN_ALLOW */
    int32_t exit_code;
};

typedef struct rootd_plugin_decision (*rootd_plugin_decide_fn)(
    const struct rootd_plugin_request *req);

/*
 * A plugin must export:
 *
 *   struct rootd_plugin_decision rootd_plugin_decide(
 *       const struct rootd_plugin_request *req);
 *
 * Rootd loads the two plugins with RTLD_LOCAL. In deny mode only deny.so is
 * consulted and the result is forced to DENY. In allowlist mode only
 * allowlist.so can grant access; any error or invalid answer is DENY.
 */

#endif /* MIMI_PLUGIN_H */
