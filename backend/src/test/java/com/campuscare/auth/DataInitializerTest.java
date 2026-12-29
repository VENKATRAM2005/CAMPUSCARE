package com.campuscare.auth;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.campuscare.config.DataInitializer;
import com.campuscare.entity.Role;
import com.campuscare.entity.User;
import com.campuscare.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;

class DataInitializerTest {

    @Test
    void provisionsOnlyExplicitFirstAdminWithHashedPasswordAndFirstLoginRequired() {
        UserRepository repository = org.mockito.Mockito.mock(UserRepository.class);
        BCryptPasswordEncoder encoder = new BCryptPasswordEncoder();
        when(repository.count()).thenReturn(0L);
        DataInitializer initializer = new DataInitializer(
                repository, encoder, false, "", "ADMIN-PORTFOLIO", "Initial Admin", "admin@example.test",
                "StrongBootstrap@123");

        initializer.run();

        var captor = org.mockito.ArgumentCaptor.forClass(User.class);
        verify(repository).save(captor.capture());
        User provisioned = captor.getValue();
        assertEquals(Role.ADMIN, provisioned.getRole());
        assertTrue(provisioned.getFirstLogin());
        assertTrue(encoder.matches("StrongBootstrap@123", provisioned.getPassword()));
        assertFalse(provisioned.getPassword().equals("StrongBootstrap@123"));
    }

    @Test
    void refusesAnEmptyProductionDatabaseWithoutBootstrapCredentials() {
        UserRepository repository = org.mockito.Mockito.mock(UserRepository.class);
        when(repository.count()).thenReturn(0L);
        DataInitializer initializer = new DataInitializer(repository, new BCryptPasswordEncoder(), false, "",
                "", "", "", "");

        assertThrows(IllegalStateException.class, initializer::run);
        verify(repository, never()).save(any());
    }
}
