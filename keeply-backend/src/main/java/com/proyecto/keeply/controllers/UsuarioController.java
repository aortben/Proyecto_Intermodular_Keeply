package com.proyecto.keeply.controllers;

import com.proyecto.keeply.entities.Usuario;
import com.proyecto.keeply.security.UsuarioActual;
import com.proyecto.keeply.services.UsuarioService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.Map;

/**
 * Controlador REST encargado de la gestión de las cuentas de Usuario.
 * Permite consultar perfiles públicos y que cada usuario modifique o borre su propia cuenta.
 * El alta de usuarios se hace en AuthController.
 */
@RestController
@RequestMapping("/api/usuarios")
@RequiredArgsConstructor
public class UsuarioController {

    private final UsuarioService usuarioService;
    private final UsuarioActual usuarioActual;

    /**
     * Obtiene el perfil de un usuario específico mediante su ID numérico.
     * @param id ID del usuario.
     * @return 200 OK con el perfil, o 404 si no existe.
     */
    @GetMapping("/{id}")
    public ResponseEntity<Usuario> getUsuarioById(@PathVariable Integer id) {
        return usuarioService.findById(id)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Obtiene el perfil de un usuario mediante su nombre de usuario (alias/username).
     * Es ideal para generar perfiles públicos (ej. /usuario/juan).
     * @param nombreUsuario String exacto del nombre.
     */
    @GetMapping("/nombre/{nombreUsuario}")
    public ResponseEntity<Usuario> getUsuarioByNombre(@PathVariable String nombreUsuario) {
        return usuarioService.findByNombreUsuario(nombreUsuario)
                .map(ResponseEntity::ok)
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Actualiza exclusivamente la URL del avatar del usuario.
     * Usado por el componente Navbar en frontend para cambiar la foto rápidamente.
     * 
     * @param id ID del usuario.
     * @param body JSON que contiene el campo "avatarUrl".
     * @return 200 OK con el nuevo avatar en formato JSON.
     */
    @PutMapping("/{id}/avatar")
    public ResponseEntity<?> updateAvatar(@PathVariable Integer id, @RequestBody Map<String, String> body) {
        usuarioActual.exigirQueSea(id);
        return usuarioService.findById(id)
                .map(usuario -> {
                    // Sustituye el avatar antiguo por el nuevo que envía el cliente
                    usuario.setAvatarUrl(body.get("avatarUrl"));
                    usuarioService.save(usuario);
                    return ResponseEntity.ok(Map.of("avatarUrl", usuario.getAvatarUrl() != null ? usuario.getAvatarUrl() : ""));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Actualiza los banners personalizados de las bibliotecas del usuario.
     * Los banners se almacenan como un String serializado en JSON dentro de la base de datos.
     * 
     * @param id ID del usuario.
     * @param body JSON que contiene el campo "customBanners".
     * @return 200 OK con el JSON actualizado.
     */
    @PutMapping("/{id}/banners")
    public ResponseEntity<?> updateBanners(@PathVariable Integer id, @RequestBody Map<String, String> body) {
        usuarioActual.exigirQueSea(id);
        return usuarioService.findById(id)
                .map(usuario -> {
                    // Guarda la preferencia estética del usuario
                    usuario.setCustomBanners(body.get("customBanners"));
                    usuarioService.save(usuario);
                    return ResponseEntity.ok(Map.of("customBanners", usuario.getCustomBanners() != null ? usuario.getCustomBanners() : "{}"));
                })
                .orElse(ResponseEntity.notFound().build());
    }

    /**
     * Borra la cuenta completa de un usuario del sistema.
     * @param id ID a dar de baja.
     */
    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteUsuario(@PathVariable Integer id) {
        usuarioActual.exigirQueSea(id);
        if (!usuarioService.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        usuarioService.deleteById(id);
        return ResponseEntity.noContent().build();
    }
}
