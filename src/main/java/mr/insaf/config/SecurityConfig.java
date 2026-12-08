
package mr.insaf.config;

import jakarta.servlet.DispatcherType;
import jakarta.servlet.http.HttpServletResponse;
import mr.insaf.auth.MembershipSecurityConfigurer;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.dao.DaoAuthenticationProvider;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.www.BasicAuthenticationEntryPoint;

import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;

import org.springframework.security.web.csrf.CsrfTokenRepository;
import org.springframework.security.web.csrf.HttpSessionCsrfTokenRepository;

import org.springframework.web.cors.CorsConfiguration;
import org.springframework.web.cors.CorsConfigurationSource;
import org.springframework.web.cors.UrlBasedCorsConfigurationSource;

import java.util.List;

@Configuration
public class SecurityConfig {

    @Bean
    SecurityContextRepository securityContextRepository() {
        return new HttpSessionSecurityContextRepository();
    }

    @Bean
    CsrfTokenRepository csrfTokenRepository() {
        return new HttpSessionCsrfTokenRepository();
    }

    @Bean
    SecurityFilterChain chain(
            HttpSecurity http,

            @Qualifier("devAuthenticationProvider")
            ObjectProvider<DaoAuthenticationProvider> providers,

            ObjectProvider<MembershipSecurityConfigurer> membership,

            SecurityContextRepository securityContextRepository,

            CsrfTokenRepository csrfTokenRepository

    ) throws Exception {

        var dev = providers.getIfAvailable();

        var integration = membership.getIfAvailable();

        if (dev != null && integration != null) {
            throw new IllegalStateException(
                    "Choisir une seule source d’authentification"
            );
        }

        var devChallenge = new BasicAuthenticationEntryPoint();

        devChallenge.setRealmName("INSAF Development");

        http.cors(Customizer.withDefaults())

                // Persistance de la session Spring Security
                .securityContext(context -> context
                        .securityContextRepository(
                                securityContextRepository
                        )
                )

                // Protection CSRF
                .csrf(csrf -> csrf
                        .csrfTokenRepository(
                                csrfTokenRepository
                        )
                )

                // Gestion des erreurs d'authentification
                .exceptionHandling(errors ->
                        errors.authenticationEntryPoint(
                                (request, response, error) -> {

                                    if (dev != null
                                            && "navigate".equals(
                                            request.getHeader(
                                                    "Sec-Fetch-Mode"
                                            ))
                                            && request.getRequestURI()
                                            .equals(
                                                    request.getContextPath()
                                                            + "/api/me"
                                            )) {

                                        devChallenge.commence(
                                                request,
                                                response,
                                                error
                                        );

                                        return;
                                    }

                                    response.setStatus(
                                            HttpStatus.UNAUTHORIZED.value()
                                    );
                                }
                        )
                )

                .authorizeHttpRequests(access -> {

                    // Gestion des erreurs internes
                    access.dispatcherTypeMatchers(
                            DispatcherType.ERROR
                    ).permitAll();

                    // Health check AWS
                    access.requestMatchers(
                            "/actuator/health"
                    ).permitAll();

                    // =====================================
                    // AUTHENTIFICATION OTP
                    // =====================================

                    access.requestMatchers(
                            HttpMethod.GET,
                            "/api/csrf"
                    ).permitAll();

                    access.requestMatchers(
                            HttpMethod.POST,
                            "/api/auth/request-otp",
                            "/api/auth/verify-otp",
                            "/api/auth/donateur/request-otp",
                            "/api/auth/donateur/verify-otp"
                    ).permitAll();

                    // =====================================
                    // UTILISATEUR CONNECTE
                    // =====================================

                    access.requestMatchers(
                            HttpMethod.GET,
                            "/api/me"
                    ).authenticated();

                    // =====================================
                    // COTISATIONS
                    // =====================================

                    access.requestMatchers(
                            HttpMethod.GET,
                            "/api/echeances"
                    ).hasAnyRole("ADMIN", "MILITANT");

                    // =====================================
                    // PAIEMENTS
                    // =====================================

                    access.requestMatchers(
                            HttpMethod.GET,
                            "/api/paiements",
                            "/api/paiements/*",
                            "/api/paiements/operateurs"
                    ).hasRole("MILITANT");

                    access.requestMatchers(
                            HttpMethod.POST,
                            "/api/paiements",
                            "/api/paiements/*/simulation"
                    ).hasRole("MILITANT");

                    // =====================================
                    // ADMINISTRATION
                    // =====================================

                    access.requestMatchers(
                            HttpMethod.GET,
                            "/api/militants",
                            "/api/categories",
                            "/api/dons",
                            "/actuator/info"
                    ).hasRole("ADMIN");

                    access.requestMatchers(
                            HttpMethod.POST,
                            "/api/militants",
                            "/api/categories",
                            "/api/echeances"
                    ).hasRole("ADMIN");

                    // =====================================
                    // DONS DU MILITANT
                    // =====================================

                    // =====================================
// DONS DES MILITANTS ET DONATEURS
// =====================================

                    access.requestMatchers(
                            HttpMethod.GET,
                            "/api/mes-dons",
                            "/api/mes-dons/paiements",
                            "/api/mes-dons/paiements/*"
                    ).hasAnyRole("MILITANT", "DONATEUR");

                    access.requestMatchers(
                            HttpMethod.POST,
                            "/api/mes-dons",
                            "/api/mes-dons/paiements"
                    ).hasAnyRole("MILITANT", "DONATEUR");

// Ancienne route réservée aux militants
                    access.requestMatchers(
                            HttpMethod.GET,
                            "/api/dons/mes-dons"
                    ).hasRole("MILITANT");

                    // =====================================
                    // ADMINISTRATION DES DONS
                    // =====================================

                    // =====================================
// ADMINISTRATION DES DONS
// =====================================

                    access.requestMatchers(
                            HttpMethod.GET,
                            "/api/admin/dons",
                            "/api/admin/dons/**"
                    ).hasRole("ADMIN");

                    access.requestMatchers(
                            HttpMethod.PUT,
                            "/api/admin/dons/*/valider",
                            "/api/admin/dons/*/rejeter"
                    ).hasRole("ADMIN");

                    access.requestMatchers(
                            HttpMethod.POST,
                            "/api/dons"
                    ).denyAll();


                    // =====================================
// ESPACE DONATEUR EXTERNE
// =====================================

                    access.requestMatchers(
                            HttpMethod.GET,
                            "/api/donateurs/me"
                    ).hasRole("DONATEUR");

                    access.requestMatchers(
                            HttpMethod.PUT,
                            "/api/donateurs/profil"
                    ).hasRole("DONATEUR");

                    access.requestMatchers(
                            HttpMethod.POST,
                            "/api/donateurs/documents",
                            "/api/donateurs/soumettre"
                    ).hasRole("DONATEUR");

// =====================================
// ADMINISTRATION DES DONATEURS
// =====================================

                    access.requestMatchers(
                            HttpMethod.GET,
                            "/api/admin/donateurs",
                            "/api/admin/donateurs/**"
                    ).hasRole("ADMIN");

                    access.requestMatchers(
                            HttpMethod.PUT,
                            "/api/admin/donateurs/*/valider",
                            "/api/admin/donateurs/*/rejeter"
                    ).hasRole("ADMIN");

                    access.requestMatchers(
                            HttpMethod.POST,
                            "/api/auth/utilisateur/request-otp",
                            "/api/auth/utilisateur/verify-otp"
                    ).permitAll();

                    // =====================================
// TABLEAU DE BORD ADMINISTRATEUR
// =====================================

                    access.requestMatchers(
                            HttpMethod.GET,
                            "/api/admin/dashboard"
                    ).hasRole("ADMIN");

                    // Refuser toutes les autres requêtes
                    access.anyRequest().denyAll();
                });

        // Authentification Basic existante en développement
        if (dev != null) {

            http.authenticationProvider(dev)

                    .httpBasic(basic -> basic
                            .authenticationEntryPoint(devChallenge)
                    );
        }

        // Future intégration avec le CRM
        if (integration != null) {
            integration.configure(http);
        }

        // Déconnexion et destruction de la session
        http.logout(logout -> logout
                .logoutUrl("/api/auth/logout")
                .invalidateHttpSession(true)
                .clearAuthentication(true)
                .deleteCookies("JSESSIONID")
                .logoutSuccessHandler(
                        (request, response, authentication) ->
                                response.setStatus(
                                        HttpStatus.NO_CONTENT.value()
                                )
                )
                .permitAll()
        );

        return http.build();
    }

    @Bean
    CorsConfigurationSource cors(
            @Value("${app.cors-origin}") String origin) {

        CorsConfiguration config = new CorsConfiguration();

        config.setAllowedOrigins(
                List.of(origin)
        );

        config.setAllowedMethods(
                List.of("GET", "POST", "PUT", "OPTIONS")
        );

        config.setAllowedHeaders(
                List.of(
                        "Authorization",
                        "Content-Type",
                        "X-CSRF-TOKEN",
                        "Idempotency-Key"
                )
        );

        // Autoriser les cookies de session
        config.setAllowCredentials(true);

        UrlBasedCorsConfigurationSource source =
                new UrlBasedCorsConfigurationSource();

        source.registerCorsConfiguration("/**", config);

        return source;
    }
}
