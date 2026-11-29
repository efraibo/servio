// 🔵
package app.servio.acesso;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextImpl;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** A API de login (ADR-0002, regras 3 e 9). A sessão só é criada depois de a senha conferir. */
@RestController
class ControladorDeLogin {

    private final Autenticador autenticador;
    private final SecurityContextRepository contextos = new HttpSessionSecurityContextRepository();

    ControladorDeLogin(Autenticador autenticador) {
        this.autenticador = autenticador;
    }

    record Credencial(String email, String senha) {

        /** O padrão do record poria a senha em qualquer log. */
        @Override
        public String toString() {
            return "Credencial";
        }
    }

    record Falha(String mensagem) {}

    @PostMapping("/api/{slug}/login")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    void entrar(
            @PathVariable String slug,
            @RequestBody Credencial credencial,
            HttpServletRequest requisicao,
            HttpServletResponse resposta) {
        var principal = autenticador.autenticar(slug, credencial.email(), credencial.senha());
        var autenticacao = UsernamePasswordAuthenticationToken.authenticated(
                principal, null, List.of(new SimpleGrantedAuthority("ROLE_" + principal.perfil())));
        contextos.saveContext(new SecurityContextImpl(autenticacao), requisicao, resposta);
    }

    // o padrão registra a mensagem do leitor de JSON, que cita o corpo e pode levar a senha
    @ExceptionHandler(HttpMessageNotReadableException.class)
    @ResponseStatus(HttpStatus.BAD_REQUEST)
    void recusarCorpoIlegivel() {}

    // ProblemDetail levaria o caminho, e o corpo deixaria de ser sempre o mesmo (RN-20, RN-21)
    @ExceptionHandler
    ResponseEntity<Falha> recusar(LoginInvalidoException falha) {
        return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .contentType(MediaType.APPLICATION_JSON)
                .body(new Falha(falha.getMessage()));
    }
}
