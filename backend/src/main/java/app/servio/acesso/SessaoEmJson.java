// 🔵
package app.servio.acesso;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.convert.ConversionService;
import org.springframework.core.convert.support.GenericConversionService;
import org.springframework.security.jackson.SecurityJacksonModules;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.jsontype.BasicPolymorphicTypeValidator;

/**
 * Os atributos da sessão são gravados em JSON, nunca em serialização Java (ADR-0002, regra 9). O Spring
 * Session procura este bean pelo nome.
 */
@Configuration(proxyBeanMethods = false)
class SessaoEmJson {

    @Bean
    ConversionService springSessionConversionService() {
        // só os tipos do Spring Security e o principal podem ser reconstruídos a partir do banco
        var permitidos = BasicPolymorphicTypeValidator.builder().allowIfSubType(UsuarioAutenticado.class);
        var json = JsonMapper.builder()
                .addModules(SecurityJacksonModules.getModules(getClass().getClassLoader(), permitidos))
                .build();
        var conversao = new GenericConversionService();
        conversao.addConverter(Object.class, byte[].class, json::writeValueAsBytes);
        conversao.addConverter(byte[].class, Object.class, bytes -> json.readValue(bytes, Object.class));
        return conversao;
    }
}
