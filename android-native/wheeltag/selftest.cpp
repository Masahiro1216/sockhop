// Self-test for the native parts of libwheeltag (not shipped in the app).
// Builds for the host and for Android, so the two outputs can be compared.
//   selftest fp  <pcm.s16le> <rate> <channels>   prints the AcoustID fingerprint
//   selftest tag <file>                          writes tags, reads them back
// SPDX-License-Identifier: GPL-2.0-or-later
#include <chromaprint.h>
#include <fileref.h>
#include <tpropertymap.h>
#include <cstdio>
#include <cstdlib>
#include <cstring>
#include <vector>

static int fp(const char *path, int rate, int ch) {
    FILE *f = fopen(path, "rb");
    if (!f) return 2;
    std::vector<int16_t> pcm;
    int16_t buf[4096];
    size_t n;
    while ((n = fread(buf, 2, 4096, f)) > 0) pcm.insert(pcm.end(), buf, buf + n);
    fclose(f);
    ChromaprintContext *ctx = chromaprint_new(CHROMAPRINT_ALGORITHM_DEFAULT);
    chromaprint_start(ctx, rate, ch);
    chromaprint_feed(ctx, pcm.data(), (int)pcm.size());
    chromaprint_finish(ctx);
    char *out = nullptr;
    chromaprint_get_fingerprint(ctx, &out);
    printf("duration=%d\nfingerprint=%s\n", (int)(pcm.size() / ch / rate), out);
    chromaprint_dealloc(out);
    chromaprint_free(ctx);
    return 0;
}

static int tag(const char *path) {
    {
        TagLib::FileRef r(path);
        if (r.isNull()) { printf("cannot open\n"); return 3; }
        TagLib::PropertyMap m = r.file()->properties();
        m.replace("TITLE", TagLib::StringList(TagLib::String("朝のうた ✓", TagLib::String::UTF8)));
        m.replace("ARTIST", TagLib::StringList(TagLib::String("あおぞらバンド", TagLib::String::UTF8)));
        m.replace("TRACKNUMBER", TagLib::StringList("1"));
        r.file()->setProperties(m);
        if (!r.save()) { printf("save failed\n"); return 4; }
    }
    TagLib::FileRef r(path);
    TagLib::PropertyMap m = r.file()->properties();
    printf("%s", m.toString().to8Bit(true).c_str());
    return 0;
}

int main(int argc, char **argv) {
    if (argc == 5 && !strcmp(argv[1], "fp")) return fp(argv[2], atoi(argv[3]), atoi(argv[4]));
    if (argc == 3 && !strcmp(argv[1], "tag")) return tag(argv[2]);
    fprintf(stderr, "usage: selftest fp <pcm> <rate> <ch> | tag <file>\n");
    return 1;
}
