# Reuse the upstream source list. No high-resolution packs or NTSC filter.
CORE_DIR := fceumm/src
HAVE_NTSC := 0
HAVE_HDPACK := 0
WANT_32BPP := 0
include fceumm/Makefile.common
OBJECTS := $(patsubst %.c,$(OUT)/%.o,$(SOURCES_C))
INCLUDES := $(INCFLAGS) -I$(FRONTEND)
FLAGS := -std=gnu11 -O2 -fPIC -ffunction-sections -fdata-sections -fno-strict-aliasing $(CPUFLAGS)
COMMON := $(FRONTEND)/fcehost.c $(FRONTEND)/fcehost.h
.PHONY: core
core: $(OBJECTS)

$(OUT)/%.o: %.c $(FRONTEND)/Core.mk
	@mkdir -p $(@D)
	@$(CC) $(FLAGS) $(INCLUDES) $(COREDEFINES) -DGIT_VERSION='" fb919fb"' -c $< -o $@

$(OUT)/libretrolan.so: $(OBJECTS) $(COMMON) $(FRONTEND)/android.c $(FRONTEND)/exports.map
	$(CC) $(FLAGS) $(INCLUDES) -shared -Wl,-z,defs,-z,max-page-size=16384,-soname,libretrolan.so \
		-Wl,--gc-sections,--version-script=$(FRONTEND)/exports.map -Wl,-s \
		$(FRONTEND)/fcehost.c $(FRONTEND)/android.c $(OUT)/fceumm/src/*.o \
		$(OUT)/fceumm/src/boards/*.o $(OUT)/fceumm/src/input/*.o \
		$(OUT)/fceumm/src/drivers/libretro/*.o $(OUT)/fceumm/src/drivers/libretro/libretro-common/*/*.o \
		-o $@ -landroid -ldl -lm -lz

$(OUT)/smoke: $(OBJECTS) $(COMMON) $(TESTS)/native_host.c
	@$(CC) $(FLAGS) $(INCLUDES) $(FRONTEND)/fcehost.c $(TESTS)/native_host.c $(OBJECTS) -ldl -lm -lz -o $@
