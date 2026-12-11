package com.stormvr.app.core;

import java.text.Normalizer;
import java.util.Locale;

/**
 * Comandos de VOZ em português (com o celular preso na cabeça não dá para tocar na tela).
 * Recebe o texto reconhecido pelo Android e devolve o comando. Aceita variações ("recentralizar", "centraliza",
 * "olhar pra frente"...), ignora acentos, maiúsculas e palavras de enchimento ("por favor", "ok storm").
 * Java puro (testado no PC).
 */
public final class VoiceCommands {
    private VoiceCommands() {}

    public enum Cmd {
        NONE,
        RECENTER,        // olhar para frente de novo
        CAMERA,          // liga/desliga o modo câmera (ver o quarto)
        CAMERA_ON,
        CAMERA_OFF,
        MENU,            // botão de sistema (painel do SteamVR)
        MENU_LEFT,       // menu do controle esquerdo (menu do jogo)
        BTN_A, BTN_B, BTN_X, BTN_Y,
        TRIGGER_RIGHT,   // "atirar"
        TRIGGER_LEFT,
        KEYBOARD,        // teclado virtual
        STOP_LISTENING   // "parar de ouvir"
    }

    /** Minúsculas, sem acentos, sem pontuação, espaços simples. */
    public static String normalize(String s) {
        if (s == null) return "";
        String n = Normalizer.normalize(s.toLowerCase(Locale.ROOT), Normalizer.Form.NFD).replaceAll("\\p{M}+", "");
        n = n.replaceAll("[^a-z0-9 ]", " ").replaceAll("\\s+", " ").trim();
        // enchimento comum
        n = (" " + n + " ").replace(" por favor ", " ").replace(" ok storm ", " ").replace(" storm ", " ")
            .replace(" ai ", " ").replace(" ei ", " ").trim();
        return n;
    }

    private static boolean has(String n, String... words) {
        for (String w : words) if ((" " + n + " ").contains(" " + w + " ")) return true;
        return false;
    }

    /** Comando de uma frase reconhecida (ou NONE). Frases longas demais (conversa) são ignoradas. */
    public static Cmd parse(String text) {
        final String n = normalize(text);
        if (n.isEmpty()) return Cmd.NONE;
        if (n.split(" ").length > 6) return Cmd.NONE;           // conversa no Discord, não um comando

        if (has(n, "parar de ouvir", "para de ouvir", "desligar voz", "desliga a voz", "silencio")) return Cmd.STOP_LISTENING;
        if (has(n, "recentralizar", "recentraliza", "centralizar", "centraliza", "recentrar", "centro", "olhar pra frente",
                "olhar para frente", "frente", "resetar visao", "reset")) return Cmd.RECENTER;
        if (has(n, "camera", "ambiente", "ver o quarto", "ver quarto", "passthrough")) {
            if (has(n, "desligar", "desliga", "fechar", "fecha", "tirar", "tira", "sair", "sai")) return Cmd.CAMERA_OFF;
            if (has(n, "ligar", "liga", "abrir", "abre", "mostrar", "mostra", "ver")) return Cmd.CAMERA_ON;
            return Cmd.CAMERA;
        }
        if (has(n, "teclado")) return Cmd.KEYBOARD;
        if (has(n, "menu do jogo", "menu esquerdo", "pausar", "pausa", "pause")) return Cmd.MENU_LEFT;
        if (has(n, "menu", "painel", "steam", "sistema")) return Cmd.MENU;
        if (has(n, "atirar", "atira", "disparar", "dispara", "tiro", "fogo", "gatilho")) {
            return has(n, "esquerda", "esquerdo") ? Cmd.TRIGGER_LEFT : Cmd.TRIGGER_RIGHT;
        }
        // botões: "botão a", "aperta a", "apertar b"... sozinha a letra é curta demais (confunde com "a" de frases)
        if (has(n, "botao", "aperta", "apertar", "aperte", "tecla")) {
            if (has(n, "a")) return Cmd.BTN_A;
            if (has(n, "b", "be", "bê")) return Cmd.BTN_B;
            if (has(n, "x", "xis")) return Cmd.BTN_X;
            if (has(n, "y", "ipsilon", "ypsilon")) return Cmd.BTN_Y;
        }
        if (n.equals("xis")) return Cmd.BTN_X;
        if (n.equals("ipsilon") || n.equals("ypsilon")) return Cmd.BTN_Y;
        return Cmd.NONE;
    }

    /** Bits KBT_HB_* (protocol.h) que o comando aperta no SteamVR, ou 0 se ele é tratado no próprio celular. */
    public static int buttons(Cmd c) {
        switch (c) {
            case MENU_LEFT: return 1;        // KBT_HB_MENU_L
            case MENU: return 1 << 1;        // KBT_HB_SYSTEM
            case BTN_A: return 1 << 2;
            case BTN_B: return 1 << 3;
            case BTN_X: return 1 << 4;
            case BTN_Y: return 1 << 5;
            case TRIGGER_RIGHT: return 1 << 6;
            case TRIGGER_LEFT: return 1 << 7;
            default: return 0;
        }
    }

    /** Frase curta para mostrar/falar quando o comando é reconhecido. */
    public static String describe(Cmd c) {
        switch (c) {
            case RECENTER: return "Recentralizado";
            case CAMERA: return "Câmera";
            case CAMERA_ON: return "Câmera ligada";
            case CAMERA_OFF: return "Câmera desligada";
            case MENU: return "Menu do SteamVR";
            case MENU_LEFT: return "Menu do jogo";
            case BTN_A: return "Botão A";
            case BTN_B: return "Botão B";
            case BTN_X: return "Botão X";
            case BTN_Y: return "Botão Y";
            case TRIGGER_RIGHT: return "Gatilho direito";
            case TRIGGER_LEFT: return "Gatilho esquerdo";
            case KEYBOARD: return "Teclado";
            case STOP_LISTENING: return "Comandos de voz desligados";
            default: return "";
        }
    }
}
