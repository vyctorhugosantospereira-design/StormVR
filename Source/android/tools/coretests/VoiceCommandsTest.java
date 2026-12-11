import com.stormvr.app.core.VoiceCommands;
import com.stormvr.app.core.VoiceCommands.Cmd;

public final class VoiceCommandsTest {
    static void is(String s, Cmd c) { Cmd got = VoiceCommands.parse(s); T.ok(got == c, "\"" + s + "\" -> " + c + " (obtido " + got + ")"); }
    public static void run() {
        T.section("VoiceCommands");
        is("Recentralizar", Cmd.RECENTER); is("centraliza aí", Cmd.RECENTER); is("olhar pra frente", Cmd.RECENTER); is("OK Storm, recentrar por favor", Cmd.RECENTER);
        is("câmera", Cmd.CAMERA); is("mostrar câmera", Cmd.CAMERA_ON); is("ver o quarto", Cmd.CAMERA_ON); is("desligar a câmera", Cmd.CAMERA_OFF); is("tira a camera", Cmd.CAMERA_OFF);
        is("menu", Cmd.MENU); is("abrir o painel", Cmd.MENU); is("menu do jogo", Cmd.MENU_LEFT); is("pausar", Cmd.MENU_LEFT);
        is("botão A", Cmd.BTN_A); is("aperta o B", Cmd.BTN_B); is("botão x", Cmd.BTN_X); is("xis", Cmd.BTN_X); is("apertar Y", Cmd.BTN_Y);
        is("atirar", Cmd.TRIGGER_RIGHT); is("fogo!", Cmd.TRIGGER_RIGHT); is("atirar com a esquerda", Cmd.TRIGGER_LEFT);
        is("teclado", Cmd.KEYBOARD); is("parar de ouvir", Cmd.STOP_LISTENING);
        // conversa nao vira comando
        is("a gente vai pra frente depois que terminar essa fase", Cmd.NONE);
        is("a", Cmd.NONE); is("", Cmd.NONE); is(null, Cmd.NONE); is("tudo bem", Cmd.NONE);
        T.ok(VoiceCommands.buttons(Cmd.BTN_A) == 4 && VoiceCommands.buttons(Cmd.MENU) == 2 && VoiceCommands.buttons(Cmd.TRIGGER_LEFT) == 128, "bits iguais aos KBT_HB_* do protocol.h");
        T.ok(VoiceCommands.buttons(Cmd.RECENTER) == 0, "recentralizar e feito no celular");
    }
}
