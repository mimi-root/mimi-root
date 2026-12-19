CC ?= cc
CFLAGS ?= -O2 -Wall -Wextra -std=c11
MODDIR := mimi

all: $(MODDIR)/rootd $(MODDIR)/su $(MODDIR)/allowlist.so $(MODDIR)/deny.so

$(MODDIR)/rootd: rootd.c common.h plugin.h
	$(CC) $(CFLAGS) -fPIE -pie -o $@ rootd.c -ldl

$(MODDIR)/su: su.c common.h
	$(CC) $(CFLAGS) -fPIE -pie -o $@ su.c

$(MODDIR)/allowlist.so: allowlist.c common.h plugin.h
	$(CC) $(CFLAGS) -fPIC -shared -o $@ allowlist.c

$(MODDIR)/deny.so: deny.c common.h plugin.h
	$(CC) $(CFLAGS) -fPIC -shared -o $@ deny.c

clean:
	rm -f $(MODDIR)/rootd $(MODDIR)/su $(MODDIR)/allowlist.so $(MODDIR)/deny.so

.PHONY: all clean
