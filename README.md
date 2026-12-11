# 🌩️ StormVR

**Transformando smartphones em experiências de realidade virtual.**

O StormVR é um projeto independente criado por OLUKE, com o objetivo de transformar smartphones comuns em dispositivos de realidade virtual, oferecendo uma alternativa acessível para quem deseja experimentar VR sem precisar investir em um headset dedicado.

---

## 🚀 Sobre o projeto

O StormVR reúne diferentes componentes de software e hardware:

### 📱 Aplicativo Android
Aplicativo responsável pelas funcionalidades do StormVR no smartphone.

### 🖥️ Driver Windows
Driver de sistema para Windows responsável pela integração do StormVR com o computador.

### 🎮 Driver DroidDeck
Driver que adiciona compatibilidade com os controles StormVR no DroidDeck, permitindo utilizar o smartphone como controle para jogos de PC VR, mesmo sem possuir um headset VR.

### 🔧 Firmware ESP32
Firmware desenvolvido para os controles baseados em ESP32.

---

## 🔧 Melhorias deste fork

Fork do StormVR original do OLUKE (licença mantida, créditos ao autor). O que este fork acrescenta:

- **Plano B sem ARCore:** em celulares sem ARCore (ex.: Poco X7), mãos e modo câmera funcionam pela câmera direta (Camera2). Só o 6DoF fica de fora.
- **Reprojeção no modo SteamVR:** o PC manda os olhos sem lente; o celular faz a lente e gira cada quadro pela orientação mais nova da cabeça. Menos atraso, menos enjoo.
- **Perfis de lente** (VR Box, Shinecon, Cardboard v1/v2) + correção das bordas coloridas.
- **Mão fechada = grip** (pegar objetos) sem controle; a pinça continua sendo o gatilho.
- **Microfone do celular no PC** (via VB-CABLE, grátis) e **comandos de voz** em português ("recentralizar", "câmera", "menu", "botão A", "atirar"...).
- **Espiar o quarto:** duas batidinhas na lateral do headset ou "câmera" por voz, também dentro do SteamVR.
- **Qualidade automática** do Moonlight pelo Wi-Fi, **avisos de temperatura e bateria** dentro do VR.
- **Acha o PC sozinho** na rede (sem digitar IP) e **instalador de um clique** no Windows (`INSTALAR.bat`).
- Limpeza: senha de Wi-Fi tirada do código, binários e lixo de build fora do Git, driver Windows/Linux numa fonte só.
- **Compilação automática no GitHub** (APK + driver do Windows) e testes automáticos (`.github/workflows/build.yml`).

---

## ⚠️ Estado do desenvolvimento

O StormVR ainda está em desenvolvimento e não é um produto finalizado.

- Algumas funcionalidades podem estar incompletas.
- Existem bugs e problemas de compatibilidade.
- Alguns componentes ainda precisam de melhorias.
- O funcionamento pode variar dependendo do dispositivo e da configuração utilizada.

---

## 📜 Licença

O StormVR é distribuído sob a licença **GNU General Public License v3.0 (GPL-3.0)**.

Você pode utilizar, estudar, modificar e redistribuir o código, respeitando os termos da licença.

[Consultar a GNU GPL v3.0](https://www.gnu.org/licenses/gpl-3.0.html).

O texto completo da licença está disponível no arquivo `LICENSE` deste repositório.

---

## ☕ Apoie o desenvolvimento

Gostou do StormVR? Que tal pagar um cafezinho com croissant? 🥐☕

[☕ ME PAGUE UM CAFÉ COM CROISSANT — LIVEPIX](https://livepix.gg/oluke)

---

## 🌐 Minhas redes sociais

- 🎵 **TikTok:** [@oluke28](https://www.tiktok.com/@oluke28)
- 📸 **Instagram:** [@oluke.skull](https://www.instagram.com/oluke.skull/)
- ▶️ **YouTube:** [@OLUKE.F](https://www.youtube.com/@OLUKE.F)
- 💻 **GitHub:** [@oluke0f-art](https://github.com/oluke0f-art)

---

**Desenvolvido por OLUKE.**

🌩️ *StormVR — VR ao alcance de todos.*
