package com.omero.auth.service;

import com.omero.auth.entity.PlanWaitlist;
import com.omero.auth.entity.SubscriptionPlan;
import com.omero.auth.repository.PlanWaitlistRepository;
import com.omero.auth.repository.SubscriptionPlanRepository;
import jakarta.servlet.http.HttpServletRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class PlanWaitlistServiceTest {

    @Mock
    PlanWaitlistRepository waitlist;
    @Mock
    SubscriptionPlanRepository plans;
    @Mock
    HttpServletRequest http;

    PlanWaitlistService svc;

    @BeforeEach
    void setUp() {
        svc = new PlanWaitlistService(waitlist, plans);
        when(http.getRemoteAddr()).thenReturn("10.0.0.8");
    }

    @Test
    void rejectsShortEmail() {
        assertThrows(IllegalArgumentException.class, () -> svc.join("a@b", "whatsapp", null, http));
        verify(waitlist, never()).saveAndFlush(any());
    }

    @Test
    void rejectsControlCharsWithoutValidEmail() {
        assertThrows(IllegalArgumentException.class,
                () -> svc.join("not\nan@email", "whatsapp", null, http));
        verify(waitlist, never()).saveAndFlush(any());
    }

    @Test
    void rateLimitAfterEight() {
        SubscriptionPlan p = new SubscriptionPlan();
        p.setCode("whatsapp");
        p.setFeatures(Map.of("status", "coming_soon"));
        when(plans.findByCodeIgnoreCase("whatsapp")).thenReturn(Optional.of(p));
        when(waitlist.existsByEmailIgnoreCaseAndPlanCodeIgnoreCase(anyString(), anyString()))
                .thenReturn(false);
        when(waitlist.saveAndFlush(any(PlanWaitlist.class))).thenAnswer(inv -> inv.getArgument(0));
        for (int i = 0; i < 8; i++) {
            svc.join("u" + i + "@ex.com", "whatsapp", null, http);
        }
        assertThrows(ResponseStatusException.class,
                () -> svc.join("z@ex.com", "whatsapp", null, http));
    }

    @Test
    void storesEmailLowercase() {
        comingSoon();
        when(waitlist.existsByEmailIgnoreCaseAndPlanCodeIgnoreCase(anyString(), anyString()))
                .thenReturn(false);
        when(waitlist.saveAndFlush(any(PlanWaitlist.class))).thenAnswer(inv -> inv.getArgument(0));
        svc.join("UsEr@Ex.COM", "whatsapp", null, http);
        ArgumentCaptor<PlanWaitlist> cap = ArgumentCaptor.forClass(PlanWaitlist.class);
        verify(waitlist).saveAndFlush(cap.capture());
        assertEquals("user@ex.com", cap.getValue().getEmail());
    }

    @Test
    void concurrentDuplicateIsSilent() {
        comingSoon();
        when(waitlist.existsByEmailIgnoreCaseAndPlanCodeIgnoreCase(anyString(), anyString()))
                .thenReturn(false);
        when(waitlist.saveAndFlush(any(PlanWaitlist.class)))
                .thenThrow(new DataIntegrityViolationException("dup"));
        assertDoesNotThrow(() -> svc.join("a@ex.com", "whatsapp", null, http));
    }

    private void comingSoon() {
        SubscriptionPlan p = new SubscriptionPlan();
        p.setCode("whatsapp");
        p.setFeatures(Map.of("status", "coming_soon"));
        when(plans.findByCodeIgnoreCase("whatsapp")).thenReturn(Optional.of(p));
    }
}
