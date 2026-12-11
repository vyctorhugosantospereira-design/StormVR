// Mini-framework de testes (sem JUnit: roda com javac/java puros). Uso: ./run_tests.sh
public final class T {
    static int pass = 0, fail = 0;
    static void ok(boolean c, String what) { if (c) pass++; else { fail++; System.out.println("  FALHOU: " + what); } }
    static void near(double a, double b, double tol, String what) { ok(Math.abs(a - b) <= tol, what + " (obtido " + a + ", esperado " + b + ")"); }
    static void section(String s) { System.out.println("- " + s); }
    static int finish() { System.out.println(pass + " ok, " + fail + " falhas"); return fail == 0 ? 0 : 1; }
}
