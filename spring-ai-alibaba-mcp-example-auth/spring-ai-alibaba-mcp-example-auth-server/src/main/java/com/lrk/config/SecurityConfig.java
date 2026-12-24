package com.lrk.config;

import com.lrk.security.McpAuthFilter;
import jakarta.servlet.DispatcherType;
import lombok.extern.slf4j.Slf4j;
import com.nimbusds.jose.jwk.JWKSet;
import com.nimbusds.jose.jwk.RSAKey;
import com.nimbusds.jose.jwk.source.ImmutableJWKSet;
import com.nimbusds.jose.jwk.source.JWKSource;
import com.nimbusds.jose.proc.SecurityContext;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.factory.PasswordEncoderFactories;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.core.AuthorizationGrantType;
import org.springframework.security.oauth2.core.ClientAuthenticationMethod;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.server.authorization.client.InMemoryRegisteredClientRepository;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClient;
import org.springframework.security.oauth2.server.authorization.client.RegisteredClientRepository;
import org.springframework.security.config.annotation.web.configurers.oauth2.server.authorization.OAuth2AuthorizationServerConfigurer;
import org.springframework.security.oauth2.server.authorization.settings.AuthorizationServerSettings;
import org.springframework.security.oauth2.server.authorization.settings.TokenSettings;
import org.springframework.security.oauth2.server.resource.web.authentication.BearerTokenAuthenticationFilter;
import org.springframework.security.web.SecurityFilterChain;

import java.security.KeyPair;
import java.security.KeyPairGenerator;
import java.security.interfaces.RSAPrivateKey;
import java.security.interfaces.RSAPublicKey;
import java.time.Duration;
import java.util.UUID;

@Slf4j
@Configuration
public class SecurityConfig {

    /**
     * 授权服务器安全过滤链：处理 /oauth2/token、/.well-known/oauth-authorization-server 等端点
     */
    @Bean
    @Order(1)
    public SecurityFilterChain authorizationServerSecurityFilterChain(HttpSecurity http) throws Exception {
        OAuth2AuthorizationServerConfigurer configurer = new OAuth2AuthorizationServerConfigurer();
        // 只匹配授权服务器端点（/oauth2/token、/.well-known/oauth-authorization-server 等）
        http.securityMatcher(configurer.getEndpointsMatcher())
                .with(configurer, Customizer.withDefaults())
                .authorizeHttpRequests(authorize -> authorize.anyRequest().authenticated())  // 必须已认证
                // 令牌端点由客户端凭证/授权码自行校验，关闭这些端点的 CSRF 防护
                .csrf(csrf -> csrf.ignoringRequestMatchers(configurer.getEndpointsMatcher()));
        return http.build();
    }

    /**
     * MCP Server 安全过滤链：支持 token-1 自定义 Header、X-API-Key、OAuth2 Bearer Token 三种方式
     */
    @Bean
    @Order(2)
    public SecurityFilterChain mcpSecurityFilterChain(HttpSecurity http, McpAuthFilter mcpAuthFilter) throws Exception {
        http
                // /health 免鉴权用于探活；/error、ASYNC 放行：MCP 基于 Servlet 异步处理，
                // 异步派发会再次经过过滤链，而自定义 Header/API Key 的认证上下文不会跨线程保留，
                // 因此放行 ASYNC/ERROR 派发，避免二次拦截并掩盖真实异常
                .authorizeHttpRequests(authorize -> authorize
                        .dispatcherTypeMatchers(DispatcherType.ASYNC, DispatcherType.ERROR).permitAll()
                        .requestMatchers("/health", "/error").permitAll()
                        .anyRequest().authenticated())
                // 在 Bearer Token 过滤器之前执行自定义 Header / API Key 鉴权
                .addFilterBefore(mcpAuthFilter, BearerTokenAuthenticationFilter.class)
                // 开启 OAuth2 资源服务器：校验 Authorization: Bearer <JWT>
                .oauth2ResourceServer(oauth2 -> oauth2.jwt(Customizer.withDefaults()))
                // /mcp 是 JSON-RPC 调用端点，不依赖浏览器表单，关闭 CSRF
                .csrf(AbstractHttpConfigurer::disable);
        return http.build();
    }

    @Bean
    public PasswordEncoder passwordEncoder() {
        // 委托式编码器：根据密文前缀选择算法，注册客户端时会存储为 {bcrypt}...
        return PasswordEncoderFactories.createDelegatingPasswordEncoder();
    }

    @Bean
    public RegisteredClientRepository registeredClientRepository(PasswordEncoder passwordEncoder) {
        // 内存客户端注册表：只注册一个演示用客户端 mcp-client
        RegisteredClient client = RegisteredClient.withId(UUID.randomUUID().toString())
                .clientId("mcp-client")
                .clientSecret(passwordEncoder.encode("secret"))
                // 使用 HTTP Basic 方式传递 clientId/clientSecret
                .clientAuthenticationMethod(ClientAuthenticationMethod.CLIENT_SECRET_BASIC)
                // 仅支持客户端凭证授权（适合服务间调用，不需要用户登录）
                .authorizationGrantType(AuthorizationGrantType.CLIENT_CREDENTIALS)
                .scope("mcp.read")
                .tokenSettings(TokenSettings.builder()
                        // 访问令牌有效期 1 小时
                        .accessTokenTimeToLive(Duration.ofHours(1))
                        .build())
                .build();
        log.info("初始化内存客户端注册表，clientId：{}，授权类型：client_credentials，scope：mcp.read，令牌有效期：1 小时", "mcp-client");
        return new InMemoryRegisteredClientRepository(client);
    }

    @Bean
    public RSAKey rsaKey() {
        // 启动时生成 RSA 密钥对：私钥用于授权服务器签发 JWT，公钥用于资源服务器验签
        KeyPair keyPair = generateRsaKey();
        RSAPublicKey publicKey = (RSAPublicKey) keyPair.getPublic();
        RSAPrivateKey privateKey = (RSAPrivateKey) keyPair.getPrivate();
        String keyId = UUID.randomUUID().toString();
        log.info("生成 RSA 签名密钥对，keyId：{}", keyId);
        return new RSAKey.Builder(publicKey).privateKey(privateKey).keyID(keyId).build();
    }

    @Bean
    public JWKSource<SecurityContext> jwkSource(RSAKey rsaKey) {
        // 授权服务器通过 JWKSource 拿到签名密钥（对外也会发布公钥 JWK 集合）
        return new ImmutableJWKSet<>(new JWKSet(rsaKey));
    }

    /**
     * 资源服务器直接使用本地生成的公钥验签，避免启动时回调自身 issuer-uri 拉取 JWK。
     */
    @Bean
    public JwtDecoder jwtDecoder(RSAKey rsaKey) throws Exception {
        return NimbusJwtDecoder.withPublicKey(rsaKey.toRSAPublicKey()).build();
    }

    @Bean
    public AuthorizationServerSettings authorizationServerSettings(@Value("${auth.server.issuer:http://localhost:8105}") String issuer) {
        // issuer 会写入签发的 JWT 的 iss 字段，客户端用同一地址换取令牌
        log.info("配置授权服务器 issuer：{}", issuer);
        return AuthorizationServerSettings.builder().issuer(issuer).build();
    }

    private static KeyPair generateRsaKey() {
        // 每次启动都重新生成密钥；生产环境应使用固定的密钥或密钥库
        try {
            KeyPairGenerator keyPairGenerator = KeyPairGenerator.getInstance("RSA");
            keyPairGenerator.initialize(2048);
            return keyPairGenerator.generateKeyPair();
        } catch (Exception ex) {
            throw new IllegalStateException("Failed to generate RSA key", ex);
        }
    }
}
