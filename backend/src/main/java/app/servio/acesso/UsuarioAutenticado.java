// 🔵
package app.servio.acesso;

import java.util.UUID;

/** O principal: quem é, de qual oficina e com que perfil. */
public record UsuarioAutenticado(UUID usuario, UUID tenant, Perfil perfil) {}
