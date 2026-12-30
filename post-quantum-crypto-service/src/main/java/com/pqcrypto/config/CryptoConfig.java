package com.pqcrypto.config;

import org.bouncycastle.jce.provider.BouncyCastleProvider;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Provides the Bouncy Castle JCE provider explicitly to the crypto services,
 * so no global {@code Security.addProvider(...)} mutation is required.
 */
@Configuration
public class CryptoConfig {

    @Bean
    public BouncyCastleProvider bouncyCastleProvider() {
        return new BouncyCastleProvider();
    }
}
