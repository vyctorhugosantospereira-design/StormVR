// protocol.h - formato dos pacotes UDP entre o ESP32 e o driver SteamVR.
// ESTE ARQUIVO E IDENTICO nos dois projetos (stormvr/common e esp32_touch/include).
// Se mudar um, copie para o outro.
#pragma once
#include <stdint.h>

#define KBT_MAGIC        0x3154424Bu   // "KBT1" (little endian)
#define KBT_PORT_PC      5555          // porta UDP em que o DRIVER escuta
#define KBT_PORT_PC_LEFT 5558          // porta UDP do DRIVER so para o controle ESQUERDO (a direita usa KBT_PORT_PC). Pacotes aqui
                                       // SEMPRE ocupam a mao esquerda, mesmo se o controle disser outra coisa.
#define KBT_PORT_ESP     4210          // porta UDP local do ESP32 (recebe comandos)
#define KBT_PORT_HEAD    5556          // porta UDP do DRIVER para a pose da cabeca (celular). Canal separado
                                       // do vídeo e dos controles: a pose nunca espera por nada.
#define KBT_HEAD_MAGIC   0x31485453u   // "STH1" (little endian)

// Mascara de botoes
#define KBT_BTN_GRIP     (1u << 0)
#define KBT_BTN_TRIGGER  (1u << 1)
#define KBT_BTN_A        (1u << 2)
#define KBT_BTN_B        (1u << 3)
#define KBT_BTN_X        (1u << 4)
#define KBT_BTN_Y        (1u << 5)
#define KBT_BTN_START    (1u << 6)     // Start / System
#define KBT_BTN_L3       (1u << 7)     // clique do analogico
#define KBT_BTN_R2       (1u << 8)     // botao extra no GPIO4 (D4): "R2", reprogramavel no driver

// Flags
#define KBT_FLAG_CALIBRATING (1u << 0) // ESP32 esta calibrando o giroscopio (pose congelada)
#define KBT_FLAG_MPU_ERROR   (1u << 1) // MPU6050 nao responde (cabos SDA/SCL/alimentacao)
#define KBT_FLAG_CALIBRATED  (1u << 2) // o giroscopio ja foi calibrado desde que o ESP32 ligou
#define KBT_FLAG_HAND_LEFT   (1u << 3) // este controle e a mao ESQUERDA (padrao: direita)
#define KBT_FLAG_GAMEPAD     (1u << 4) // o controle esta em modo GAMEPAD (alternado no proprio ESP32: segure X+Y+B). O driver segue este estado.
#define KBT_FLAG_QUAT        (1u << 5) // so no KbtBlePacketQ: pacote com quaternion
#define KBT_FLAG_POS         (1u << 6) // so no KbtPacketP (celular 6DoF): o pacote traz a POSICAO do controle

// Comandos PC -> ESP32
#define KBT_CMD_CALIBRATE_GYRO 1
#define KBT_CMD_SET_MODE       2       // arg[0]: canal do ESP32 (KBT_CH_*)
#define KBT_CMD_SET_HAND       3       // arg[0]: 0 = este controle e a mao DIREITA, 1 = ESQUERDA (o ESP32 grava na memoria)

// Canal de saida do ESP32: Auto = Bluetooth se houver celular conectado, senao Wi-Fi.
// "Android" usa o Bluetooth quando conectado e cai para o Wi-Fi se o Bluetooth nao estiver conectado (SteamVR continua funcionando).
#define KBT_CH_AUTO    0
#define KBT_CH_STEAMVR 1               // so Wi-Fi/UDP (driver do PC)
#define KBT_CH_ANDROID 2               // Bluetooth LE (modo Android stand-alone); sem Bluetooth, cai para Wi-Fi

// Bluetooth LE (GATT): o ESP32 e o periferico, o celular e o central.
#define KBT_BLE_NAME         "StormVR-Ctl"        // o ESP32 acrescenta "-R" ou "-L" (mao); o app filtra pelo servico, nao pelo nome
#define KBT_BLE_SERVICE_UUID "7d0e0001-5354-4f52-4d56-525f43544c30"
#define KBT_BLE_DATA_UUID    "7d0e0002-5354-4f52-4d56-525f43544c30"   // NOTIFY: KbtBlePacket (14 bytes)
#define KBT_BLE_CMD_UUID     "7d0e0003-5354-4f52-4d56-525f43544c30"   // WRITE: [cmd, arg]

#pragma pack(push, 1)
struct KbtPacket {                 // ESP32 -> PC (~100 Hz)
    uint32_t magic;                // KBT_MAGIC
    uint16_t seq;
    uint16_t buttons;              // KBT_BTN_*
    uint16_t joyX, joyY;           // ADC bruto 0..4095 (GPIO34 / GPIO35)
    float    rpy[3];               // graus: [0]=roll (giro em X), [1]=pitch (giro em Y), [2]=yaw (giro em Z)
    float    gyro[3];              // graus/s (X,Y,Z), ja sem bias
    uint32_t uptimeMs;
    int8_t   rssi;                 // dBm
    uint8_t  flags;                // KBT_FLAG_*
};
// Mesmo conteudo do KbtPacket, mas com a orientacao em QUATERNION (sem os angulos de Euler). Os angulos de Euler (roll/pitch/yaw) ficam
// indeterminados a menos de ~1 grau do zenite (controle apontando reto para cima/baixo) e davam "pulos": o quaternion nao tem esse problema.
// Firmware novo envia SEMPRE este formato; o driver aceita os dois (KbtPacket antigo continua valendo).
#define KBT_MAGIC_Q      0x3151424Bu   // "KBQ1" (little endian)
struct KbtPacketQ {                // ESP32 -> PC (50 Hz)
    uint32_t magic;                // KBT_MAGIC_Q
    uint16_t seq;
    uint16_t buttons;              // KBT_BTN_*
    uint16_t joyX, joyY;           // ADC bruto 0..4095
    float    quat[4];              // w,x,y,z: orientacao do corpo do MPU (Madgwick, ja com MPU_MAP) em relacao ao mundo (Z = cima)
    float    gyro[3];              // graus/s (X,Y,Z), ja sem bias
    uint32_t uptimeMs;
    int8_t   rssi;                 // dBm
    uint8_t  flags;                // KBT_FLAG_*
};
// Celular no modo CONTROLE 6DoF (ARCore): KbtPacket + posicao do celular em metros, relativa ao ponto onde o usuario recentrou e no
// referencial do yaw do controle (yaw 0 = "para a frente"): pos[0] = frente, pos[1] = esquerda, pos[2] = cima. Tamanho 54 bytes.
struct KbtPacketP {
    KbtPacket base;                // flags com KBT_FLAG_POS
    float     pos[3];
};
struct KbtHmdInfo {                // driver -> celular, 64 bytes
    uint32_t magic;                // KBT_INFO_MAGIC
    uint32_t flags;                // KBT_INFO_F_*
    float    fovH, fovV;           // campo de visao de CADA olho (graus) usado na projecao
    float    ipd;                  // metros
    float    k1, k2, sep;          // lente configurada no PC (o celular usa se nao tiver perfil proprio)
    uint32_t winW, winH;           // tamanho da janela do compositor (2 olhos lado a lado)
    float    hz;                   // taxa do headset
    uint64_t echoTimeUs;           // timeUs do ultimo KbtHeadPacket recebido (relogio do celular): ping = agora - echo - echoAgeUs
    uint32_t echoAgeUs;            // quanto tempo esse pacote ficou no PC antes desta resposta
    uint32_t reserved[2];
};
// MICROFONE do celular -> PC (UDP KBT_PORT_AUDIO). O stormvr_mic.exe toca o som num cabo de audio virtual (VB-CABLE),
// que aparece como microfone para jogos e Discord. Cabecalho de 28 bytes + 'samples' amostras PCM 16 bits mono.
#define KBT_AUDIO_MAGIC  0x31415453u   // "STA1"
#define KBT_PORT_AUDIO   5561
struct KbtAudioHeader {
    uint32_t magic;                // KBT_AUDIO_MAGIC
    uint32_t session;              // muda quando o celular reinicia a captura
    uint32_t seq;                  // +1 por pacote
    uint64_t timeUs;               // relogio do celular
    uint32_t sampleRate;           // 48000
    uint16_t samples;              // amostras neste pacote (480 = 10 ms)
    uint8_t  channels;             // 1
    uint8_t  flags;                // reservado
};
// DESCOBERTA do PC na rede (o app acha o IP sozinho): o celular manda KbtDiscoverQuery em broadcast para a porta
// KBT_PORT_DISCOVER; o driver responde (unicast) com o nome do PC e as portas. Sem digitar IP.
#define KBT_DISCOVER_MAGIC  0x31445453u   // "STD1"
#define KBT_DISCOVER_REPLY  0x31525453u   // "STR1"
#define KBT_PORT_DISCOVER   5562
struct KbtDiscoverQuery {
    uint32_t magic;                // KBT_DISCOVER_MAGIC
    uint32_t nonce;                // devolvido na resposta
};
struct KbtDiscoverReply {          // 80 bytes
    uint32_t magic;                // KBT_DISCOVER_REPLY
    uint32_t nonce;
    uint16_t headPort, handPort;   // portas em uso pelo driver
    uint16_t version;              // versao do protocolo (1)
    uint16_t flags;                // bit0 = headset StormVR ativo
    char     name[64];             // nome do PC (UTF-8, termina em 0)
};
struct KbtCommand {                // PC -> ESP32
    uint32_t magic;
    uint8_t  cmd;
    uint8_t  arg[3];
};

// Celular (StormVR Android) -> driver, ~100-200 Hz. Pacote com estado COMPLETO (nunca delta):
// o driver usa sempre o mais recente e descarta pacotes velhos/fora de ordem (seq 32 bits por sessao).
struct KbtHeadPacket {
    uint32_t magic;                // KBT_HEAD_MAGIC
    uint32_t deviceId;             // id estavel do celular
    uint32_t session;              // muda a cada vez que o app abre (reinicia seq)
    uint32_t seq;                  // cresce 1 a 1 dentro da sessao
    uint64_t timeUs;               // relogio monotonico do celular em microssegundos (latencia/idade)
    uint16_t flags;                // reservado
    uint8_t  trackingMode;         // 0 = 3DoF, 1 = 6DoF (posicao real em pos[])
    uint8_t  reserved;
    float    quat[4];              // w,x,y,z: orientacao da cabeca, eixos do SteamVR (x direita, y cima, -z frente)
    uint32_t recenterCount;        // incrementa quando o usuario pede recentralizar no celular
    float    pos[3];               // posicao da cabeca (m), eixos do SteamVR (x direita, y cima, -z frente), relativa ao ultimo recentrar.
                                   // So vale com KBT_HEAD_F_POS em flags (6DoF real: ARCore + IMU, o MESMO calculo da Sala 3D).
};
#define KBT_HEAD_F_POS   (1u << 0)     // flags: pos[] e uma posicao medida (trackingMode = 1)
#define KBT_HEAD_F_EXTRA (1u << 1)     // flags: 3DoF + extras: pos[0] = inclinacao lateral (m, + = direita da cabeca), pos[1] = altura relativa (m, - = agachou), pos[2] = 0
#define KBT_HEAD_F_TIMEWARP  (1u << 2) // o celular faz REPROJECAO: o driver usa a pose crua (sem suavizar e sem prever), para o celular saber
                                       // exatamente com que orientacao cada quadro foi desenhado
#define KBT_HEAD_F_PHONELENS (1u << 3) // o celular quer fazer a LENTE (o driver manda a imagem sem distorcao). Mudar exige reiniciar o SteamVR

// Driver -> celular (UDP KBT_PORT_INFO, ~2x por segundo, para o IP de onde vem a cabeca): como o PC esta desenhando cada olho.
// O celular precisa disso para a reprojecao e a lente (campo de visao exato) e para medir o ping (eco do timeUs).
#define KBT_INFO_MAGIC   0x31495453u   // "STI1"
#define KBT_PORT_INFO    5559
#define KBT_INFO_F_PHONELENS (1u << 0) // a lente esta sendo feita no CELULAR (imagem sem distorcao) - so entao o celular pode reprojetar
#define KBT_INFO_F_RESTART   (1u << 1) // o celular pediu lente no celular mas o SteamVR ainda nao foi reiniciado
#define KBT_INFO_F_RAWPOSE   (1u << 2) // o driver esta usando a pose crua (sem suavizacao/previsao) porque o celular reprojeta
// Celular (rastreamento de maos da Sala VR) -> driver, ~60 Hz. Estado COMPLETO (nunca delta), mesma regra de sessao/seq do KbtHeadPacket.
// Posicao e direcao no referencial do CORPO, relativo ao headset e alinhado so ao giro (yaw) da cabeca:
// x = direita, y = cima, z = para TRAS (metros / vetor unitario). side[0] = mao ESQUERDA, side[1] = mao DIREITA.
#define KBT_HAND_MAGIC   0x3148424Bu   // "KBH1"
#define KBT_PORT_HAND    5557
#define KBT_HAND_F_POS   (1u << 0)     // o app permite usar a POSICAO das maos
#define KBT_HAND_F_PINCH (1u << 1)     // o app permite usar a PINCA como trigger
#define KBT_HS_TRACKED   (1u << 0)     // mao vista pela camera neste quadro
#define KBT_HS_PINCH     (1u << 1)     // pinca fechada (polegar + indicador)
#define KBT_HS_FIST      (1u << 2)     // mao FECHADA (soco) = grip. Quando ligado, a pinca deste quadro e ignorada (o polegar encosta no indicador ao fechar a mao)
// Botoes "virtuais" do celular (comandos de VOZ / gestos), no campo 'buttons' do KbtHandPacket. Sao pulsos: o celular manda o bit ligado por ~150 ms.
#define KBT_HB_MENU_L    (1u << 0)     // menu do controle esquerdo
#define KBT_HB_SYSTEM    (1u << 1)     // botao de sistema (abre o painel do SteamVR)
#define KBT_HB_A         (1u << 2)     // A (direito)
#define KBT_HB_B         (1u << 3)     // B (direito)
#define KBT_HB_X         (1u << 4)     // X (esquerdo)
#define KBT_HB_Y         (1u << 5)     // Y (esquerdo)
#define KBT_HB_TRIG_R    (1u << 6)     // gatilho direito (ex.: "atirar")
#define KBT_HB_TRIG_L    (1u << 7)     // gatilho esquerdo
struct KbtHandSide {
    uint8_t flags;                 // KBT_HS_*
    uint8_t reserved[3];
    float   pos[3];                // centro da palma
    float   aim[3];                // direcao do pulso para a base do dedo medio (unitaria)
    float   ratio;                 // abertura da pinca (0 = fechada, ~1 = aberta)
};
struct KbtHandPacket {
    uint32_t magic;                // KBT_HAND_MAGIC
    uint32_t deviceId;
    uint32_t session;
    uint32_t seq;
    uint64_t timeUs;
    uint16_t flags;                // KBT_HAND_F_*
    uint16_t buttons;              // KBT_HB_* (voz/gestos). Celular antigo manda 0 (era "reservado")
    KbtHandSide side[2];
};
struct KbtBlePacket {              // ESP32 -> celular por Bluetooth LE (14 bytes: cabe no MTU padrao de 23)
    uint16_t buttons;              // KBT_BTN_*
    uint16_t joyX, joyY;           // 0..4095
    int16_t  roll100, pitch100, yaw100;   // graus x 100 (roll, pitch, yaw como em KbtPacket::rpy)
    uint8_t  flags;                // KBT_FLAG_*
    uint8_t  seq;
};
// Versao Bluetooth com quaternion (18 bytes: cabe nos 20 bytes uteis do MTU padrao). O app distingue pelo tamanho (14 = antigo, 16 = quaternion,
// 18 = quaternion + carimbo de tempo). O carimbo (millis() do ESP32, 16 bits) e o que permite ao driver interpolar com o ritmo REAL das amostras: sem ele
// o celular so sabia a hora em que o pacote CHEGOU, e o Bluetooth entrega em rajadas (=> "pulinhos" no SteamVR).
struct KbtBlePacketQ {
    uint16_t buttons;              // KBT_BTN_*
    uint16_t joyX, joyY;           // 0..4095
    int16_t  qw, qx, qy, qz;       // quaternion x 32767 (normalizado)
    uint8_t  flags;                // KBT_FLAG_*
    uint8_t  seq;
    uint16_t t16;                  // millis() do ESP32 modulo 65536 (o app desenrola o contador)
};
#pragma pack(pop)
static_assert(sizeof(KbtBlePacketQ) == 18, "KbtBlePacketQ deve ter 18 bytes");
static_assert(sizeof(KbtBlePacket) == 14, "KbtBlePacket deve ter 14 bytes");
static_assert(sizeof(KbtHeadPacket) == 60, "KbtHeadPacket deve ter 60 bytes");
static_assert(sizeof(KbtHandSide) == 32, "KbtHandSide deve ter 32 bytes");
static_assert(sizeof(KbtHandPacket) == 92, "KbtHandPacket deve ter 92 bytes");

static_assert(sizeof(KbtPacket) == 42, "KbtPacket deve ter 42 bytes");
static_assert(sizeof(KbtPacketQ) == 46, "KbtPacketQ deve ter 46 bytes");
static_assert(sizeof(KbtPacketP) == 54, "KbtPacketP deve ter 54 bytes");
static_assert(sizeof(KbtCommand) == 8, "KbtCommand deve ter 8 bytes");
