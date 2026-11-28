// 🔵
package app.servio.acesso;

/** Verificação de credenciais (ADR-0002, regra 2). Fora deste módulo, dependa só desta interface. */
public interface Autenticador {

    /** @throws LoginInvalidoException em qualquer falha, sem dizer qual (RN-20) */
    UsuarioAutenticado autenticar(String slug, String email, String senha);
}
