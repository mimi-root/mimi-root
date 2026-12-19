/*
 * deny.so — rootd plugin: always deny.
 */

#include "plugin.h"

struct rootd_plugin_decision rootd_plugin_decide(
    const struct rootd_plugin_request *req)
{
    struct rootd_plugin_decision d;

    (void)req;
    d.decision = ROOTD_PLUGIN_DENY;
    d.exit_code = EXIT_DENIED;
    return d;
}
