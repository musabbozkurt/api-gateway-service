package com.pqcrypto;

import org.junit.jupiter.api.Test;
import org.mockito.MockedStatic;
import org.springframework.boot.SpringApplication;

import static org.mockito.Mockito.mockStatic;

class PqCryptoApplicationTest {

    @Test
    void main_ShouldRunSpringApplication_WhenInvoked() {
        // Arrange
        String[] args = {};

        try (MockedStatic<SpringApplication> application = mockStatic(SpringApplication.class)) {
            // Act
            PqCryptoApplication.main(args);

            // Assertions
            application.verify(() -> SpringApplication.run(PqCryptoApplication.class, args));
        }
    }
}
