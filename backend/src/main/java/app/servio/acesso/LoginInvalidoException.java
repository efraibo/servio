// 🔵
package app.servio.acesso;

/** A mesma para todos os motivos, inclusive conta bloqueada (RN-20; ADR-0002, regra 7). */
public class LoginInvalidoException extends RuntimeException {

    LoginInvalidoException() {
        super("E-mail ou senha inválidos. Após 5 tentativas, o acesso fica bloqueado por 15 minutos.");
    }
}
