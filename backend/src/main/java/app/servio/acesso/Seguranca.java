// 🔵
package app.servio.acesso;

import jakarta.servlet.DispatcherType;
import org.springframework.boot.autoconfigure.condition.ConditionalOnWebApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.HttpStatusEntryPoint;

/** Só o login é aberto. O CSRF é o padrão do Spring Security; a SRV-15 o ajusta para o Angular. */
@Configuration(proxyBeanMethods = false)
@ConditionalOnWebApplication
class Seguranca {

    @Bean
    SecurityFilterChain filtros(HttpSecurity http) {
        return http.authorizeHttpRequests(acesso -> acesso
                        // sem isto, um 400 viraria 401 ao passar pela página de erro
                        .dispatcherTypeMatchers(DispatcherType.ERROR).permitAll()
                        .requestMatchers(HttpMethod.POST, "/api/*/login").permitAll()
                        .anyRequest().authenticated())
                .exceptionHandling(erros -> erros.authenticationEntryPoint(
                        new HttpStatusEntryPoint(HttpStatus.UNAUTHORIZED)))
                // não guarda a requisição recusada na sessão (o token do CSRF padrão ainda cria uma; SRV-15)
                .requestCache(AbstractHttpConfigurer::disable)
                // o logout é da SRV-20
                .logout(AbstractHttpConfigurer::disable)
                .build();
    }
}
