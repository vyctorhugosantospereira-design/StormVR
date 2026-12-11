// Grava um KbtHmdInfo do driver (protocol.h) em binario: o Java (HmdLink.parse) tem que ler os mesmos valores.
#include <cstdio>
#include "../../../pc_driver/common/protocol.h"
static_assert(sizeof(KbtHmdInfo) == 64, "KbtHmdInfo tem que ter 64 bytes");
int main(int argc, char** argv) {
    KbtHmdInfo i = {};
    i.magic = KBT_INFO_MAGIC; i.flags = KBT_INFO_F_PHONELENS | KBT_INFO_F_RAWPOSE;
    i.fovH = 96.5f; i.fovV = 101.25f; i.ipd = 0.064f; i.k1 = 0.31f; i.k2 = 0.52f; i.sep = -0.015f;
    i.winW = 2400; i.winH = 1080; i.hz = 90.f; i.echoTimeUs = 123456789012ULL; i.echoAgeUs = 4321;
    FILE* f = fopen(argv[1], "wb"); fwrite(&i, sizeof(i), 1, f); fclose(f);
    return 0;
}
