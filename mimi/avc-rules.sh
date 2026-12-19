#!/system/bin/sh
# Mimi — collect avc: denied lines and print candidate allow rules.
#
# This script NEVER disables SELinux (no setenforce 0) and never applies rules.
# It only extracts scontext/tcontext/tclass/perm from logs so the rules can be
# reviewed and added through the root manager's sepolicy mechanism.
#
# Usage (as root):
#   sh avc-rules.sh [logfile]
# Without a logfile it reads dmesg, then logcat -b all.
set -e
MODDIR="${0%/*}"

collect() {
    if [ -n "$1" ]; then
        cat "$1" 2>/dev/null
    else
        dmesg 2>/dev/null
        logcat -b all -d 2>/dev/null
    fi
}

collect "$1" | grep 'avc: *denied' | \
awk '
{
    # fields: avc: denied { perms } for ... scontext=X tcontext=Y tclass=Z
    perm=""; s=""; t=""; c="";
    for (i=1; i<=NF; i++) {
        if ($i=="denied" && $(i+1)=="{") {
            j=i+2;
            while (j<=NF && $j!="}") { perm=perm " " $j; j++ }
        }
        if (index($i,"scontext=")==1) s=substr($i,10);
        if (index($i,"tcontext=")==1) t=substr($i,10);
        if (index($i,"tclass=")==1)   c=substr($i,8);
    }
    if (s!="" && t!="" && c!="") {
        # KernelSU sepolicy.rule wants bare type names, e.g.
        #   u:r:untrusted_app:s0:c123,c256 -> untrusted_app
        #   u:object_r:shell_data_file:s0  -> shell_data_file
        sub(/^[^:]*:[^:]*:/, "", s);
        sub(/:s[0-9].*$/, "", s);
        sub(/^[^:]*:[^:]*:/, "", t);
        sub(/:s[0-9].*$/, "", t);
        gsub(/[ \t]+/," ",perm);
        sub(/^ /,"",perm);
        key=s " " t " " c " " perm;
        if (!(key in seen)) {
            seen[key]=1;
            printf "allow %s %s %s { %s };\n", s, t, c, perm;
        }
    }
}'
