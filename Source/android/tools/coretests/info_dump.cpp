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
// os bits da voz no Java (VoiceCommands.buttons) tem que ser os do protocolo
static_assert(KBT_HB_MENU_L == 1 && KBT_HB_SYSTEM == 2 && KBT_HB_A == 4 && KBT_HB_B == 8 && KBT_HB_X == 16 && KBT_HB_Y == 32 && KBT_HB_TRIG_R == 64 && KBT_HB_TRIG_L == 128, "bits KBT_HB_*");
static_assert(KBT_HS_FIST == 4, "KBT_HS_FIST (o PcLink manda 4)");
static_assert(KBT_HEAD_F_TIMEWARP == 4 && KBT_HEAD_F_PHONELENS == 8 && KBT_PORT_INFO == 5559, "flags da cabeca (HmdLink.java)");
static_assert(sizeof(KbtAudioHeader) == 28 && KBT_AUDIO_MAGIC == 0x31415453u && KBT_PORT_AUDIO == 5561, "audio: MicStreamer.kt usa 28 bytes, STA1, porta 5561");
