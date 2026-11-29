// 🔵
package app.servio.acesso;

/** Limites de tamanho das entradas, em code points (RN-19, RN-22). */
final class RegrasDeEntrada {

    static final int TAMANHO_MAXIMO_DA_SENHA = 128;
    static final int TAMANHO_MAXIMO_DO_EMAIL = 254;
    /** RN-24. */
    static final int TAMANHO_MAXIMO_DO_SLUG = 63;

    private RegrasDeEntrada() {}

    static boolean cabe(String texto, int maximo) {
        return texto.codePointCount(0, texto.length()) <= maximo;
    }
}
