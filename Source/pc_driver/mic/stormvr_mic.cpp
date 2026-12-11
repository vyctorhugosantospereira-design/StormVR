// stormvr_mic.exe - MICROFONE do celular no PC.
// O app StormVR (Sala VR, modo PC) manda o audio do microfone por UDP (porta 5561). Este programa toca esse audio num
// "cabo de audio virtual": instale o VB-CABLE (gratis, https://vb-audio.com/Cable/) e o som sai em "CABLE Input".
// Nos jogos / Discord / SteamVR escolha o microfone "CABLE Output" e pronto: o microfone do celular vira o do PC.
//   stormvr_mic.exe                 -> procura "CABLE Input"; sem VB-CABLE toca na saida padrao (so para testar)
//   stormvr_mic.exe "Alto-falantes" -> toca no dispositivo cujo nome contem esse texto
// Compilar (MinGW ou Visual Studio): g++ -std=c++17 -O2 -I../common stormvr_mic.cpp -lwinmm -lws2_32 -o stormvr_mic.exe
#define WIN32_LEAN_AND_MEAN
#include <winsock2.h>
#include <ws2tcpip.h>
#include <windows.h>
#include <mmsystem.h>
#include <atomic>
#include <cctype>
#include <chrono>
#include <cstdio>
#include <cstring>
#include <mutex>
#include <string>
#include <thread>
#include <vector>
#include "protocol.h"
#include "jitter.h"

static const int kRate = 48000, kBlock = 480, kBuffers = 6;   // blocos de 10 ms; 6 na fila do Windows = 60 ms

static std::mutex g_mx;
static AudioJitter g_jit(kRate, 40, 150);
static std::atomic<bool> g_run{ true };
static std::atomic<uint32_t> g_pkts{ 0 };
static char g_from[64] = "-";

static BOOL WINAPI OnCtrl(DWORD) { g_run = false; return TRUE; }

static UINT FindDevice(const std::string& want, std::string& name) {
    const UINT n = waveOutGetNumDevs();
    for (UINT i = 0; i < n; ++i) {
        WAVEOUTCAPSA c = {};
        if (waveOutGetDevCapsA(i, &c, sizeof(c)) != MMSYSERR_NOERROR) continue;
        std::string nm = c.szPname, a = nm, b = want;
        for (auto& ch : a) ch = (char)tolower((unsigned char)ch);
        for (auto& ch : b) ch = (char)tolower((unsigned char)ch);
        if (a.find(b) != std::string::npos) { name = nm; return i; }
    }
    return WAVE_MAPPER;
}

static void Receiver() {
    WSADATA w; WSAStartup(MAKEWORD(2, 2), &w);
    SOCKET s = socket(AF_INET, SOCK_DGRAM, IPPROTO_UDP);
    DWORD to = 200; setsockopt(s, SOL_SOCKET, SO_RCVTIMEO, reinterpret_cast<const char*>(&to), sizeof(to));
    int rb = 1 << 18; setsockopt(s, SOL_SOCKET, SO_RCVBUF, reinterpret_cast<const char*>(&rb), sizeof(rb));
    sockaddr_in a = {}; a.sin_family = AF_INET; a.sin_port = htons(KBT_PORT_AUDIO); a.sin_addr.s_addr = htonl(INADDR_ANY);
    if (bind(s, reinterpret_cast<sockaddr*>(&a), sizeof(a)) == SOCKET_ERROR) {
        printf("ERRO: a porta UDP %d ja esta em uso (outro stormvr_mic aberto?)\n", KBT_PORT_AUDIO);
        g_run = false; return;
    }
    std::vector<char> buf(4096);
    while (g_run) {
        sockaddr_in from = {}; int fl = sizeof(from);
        const int n = recvfrom(s, buf.data(), (int)buf.size(), 0, reinterpret_cast<sockaddr*>(&from), &fl);
        if (n < (int)sizeof(KbtAudioHeader)) continue;
        KbtAudioHeader h; std::memcpy(&h, buf.data(), sizeof(h));
        if (h.magic != KBT_AUDIO_MAGIC || h.channels != 1 || h.sampleRate != (uint32_t)kRate) continue;
        if ((int)sizeof(h) + h.samples * 2 != n) continue;
        std::lock_guard<std::mutex> lk(g_mx);
        g_jit.Push(h.session, h.seq, reinterpret_cast<const int16_t*>(buf.data() + sizeof(h)), h.samples);
        inet_ntop(AF_INET, &from.sin_addr, g_from, sizeof(g_from));
        ++g_pkts;
    }
    closesocket(s);
}

int main(int argc, char** argv) {
    SetConsoleCtrlHandler(OnCtrl, TRUE);
    SetConsoleOutputCP(CP_UTF8);
    const std::string want = argc > 1 ? argv[1] : "CABLE Input";
    std::string devName = "saida padrao do Windows";
    const UINT dev = FindDevice(want, devName);
    printf("StormVR - microfone do celular no PC\n");
    if (dev == WAVE_MAPPER) {
        printf("AVISO: nao achei \"%s\". Instale o VB-CABLE (gratis): https://vb-audio.com/Cable/\n", want.c_str());
        printf("       Por enquanto o som sai nos alto-falantes (so para testar se esta chegando).\n");
    }
    printf("Tocando em: %s  |  no jogo/Discord use o microfone \"CABLE Output\"\n", devName.c_str());
    printf("Esperando o celular (porta UDP %d)... Ctrl+C para sair.\n", KBT_PORT_AUDIO);

    WAVEFORMATEX f = {}; f.wFormatTag = WAVE_FORMAT_PCM; f.nChannels = 1; f.nSamplesPerSec = kRate;
    f.wBitsPerSample = 16; f.nBlockAlign = 2; f.nAvgBytesPerSec = kRate * 2;
    HWAVEOUT wo = nullptr;
    if (waveOutOpen(&wo, dev, &f, 0, 0, CALLBACK_NULL) != MMSYSERR_NOERROR) { printf("ERRO: nao consegui abrir o dispositivo de audio\n"); return 1; }
    std::vector<std::vector<int16_t>> data(kBuffers, std::vector<int16_t>(kBlock));
    std::vector<WAVEHDR> hdr(kBuffers);
    for (int i = 0; i < kBuffers; ++i) {
        hdr[i] = {}; hdr[i].lpData = reinterpret_cast<LPSTR>(data[i].data()); hdr[i].dwBufferLength = kBlock * 2;
        waveOutPrepareHeader(wo, &hdr[i], sizeof(WAVEHDR));
        hdr[i].dwFlags |= WHDR_DONE;                  // livre para encher
    }
    std::thread rx(Receiver);
    timeBeginPeriod(1);
    auto lastPrint = std::chrono::steady_clock::now();
    while (g_run) {
        bool did = false;
        for (int i = 0; i < kBuffers; ++i) {
            if (!(hdr[i].dwFlags & WHDR_DONE)) continue;
            { std::lock_guard<std::mutex> lk(g_mx); g_jit.Pop(data[i].data(), kBlock); }
            hdr[i].dwFlags &= ~WHDR_DONE;
            waveOutWrite(wo, &hdr[i], sizeof(WAVEHDR));
            did = true;
        }
        if (!did) Sleep(2);
        const auto now = std::chrono::steady_clock::now();
        if (now - lastPrint > std::chrono::seconds(2)) {
            lastPrint = now;
            std::lock_guard<std::mutex> lk(g_mx);
            printf("\r%s: %u pacotes | atraso %3d ms | perdidos %u | cortes %u      ", g_from, g_pkts.load(), g_jit.QueuedMs(), g_jit.lost_, g_jit.underruns_);
            fflush(stdout);
        }
    }
    timeEndPeriod(1);
    rx.join();
    waveOutReset(wo);
    for (auto& h : hdr) waveOutUnprepareHeader(wo, &h, sizeof(WAVEHDR));
    waveOutClose(wo);
    printf("\nFim.\n");
    return 0;
}
