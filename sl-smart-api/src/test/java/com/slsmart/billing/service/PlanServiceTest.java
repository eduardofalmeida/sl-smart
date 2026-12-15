package com.slsmart.billing.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

import com.slsmart.billing.domain.Plan;
import com.slsmart.billing.dto.PlanRequest;
import com.slsmart.billing.dto.PlanUpdateRequest;
import com.slsmart.billing.repository.PlanRepository;
import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ResourceNotFoundException;
import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Sort;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.transaction.support.TransactionCallback;
import org.springframework.transaction.support.TransactionTemplate;

@ExtendWith(MockitoExtension.class)
class PlanServiceTest {

    @Mock private PlanRepository plans;
    @Mock private ApplicationEventPublisher events;
    @Mock private TransactionTemplate tx;
    private PlanService service;

    @BeforeEach
    void setUp() {
        when(tx.execute(any())).thenAnswer(inv -> inv.<TransactionCallback<?>>getArgument(0).doInTransaction(null));
        service = new PlanService(plans, events, tx);
    }

    @Test
    void createsUpdatesAndRejectsDuplicate() {
        when(plans.existsByCodeIgnoreCase("PRO")).thenReturn(false);
        when(plans.saveAndFlush(any(Plan.class))).thenAnswer(inv -> inv.getArgument(0));
        var created = service.create(new PlanRequest("pro", "Pro", "desc", new BigDecimal("249.00"),
                new BigDecimal("2490.00"), 3, 15, true, true, true, true, true));
        assertThat(created.code()).isEqualTo("PRO");
        assertThat(created.monthlyPrice()).isEqualByComparingTo("249.00");

        when(plans.existsByCodeIgnoreCase("PRO")).thenReturn(true);
        assertThatThrownBy(() -> service.create(new PlanRequest("PRO", "Pro", null, BigDecimal.ONE, BigDecimal.ONE,
                1, 1, false, false, false, false, true))).isInstanceOf(ApiException.class);

        Plan plan = new Plan("BASIC", "Basic", null, new BigDecimal("99.00"), new BigDecimal("990.00"),
                1, 5, false, false, false, false);
        ReflectionTestUtils.setField(plan, "version", 0L);
        when(plans.findById(any())).thenReturn(Optional.of(plan));
        when(plans.findAll(Sort.by("monthlyPrice"))).thenReturn(List.of(plan));
        var updated = service.update(UUID.randomUUID(), new PlanUpdateRequest("Basic+", "x", new BigDecimal("109.00"),
                new BigDecimal("1090.00"), 2, 6, true, false, true, false, true, 0L));
        assertThat(updated.name()).isEqualTo("Basic+");
        assertThat(service.list()).hasSize(1);

        when(plans.findById(any())).thenReturn(Optional.empty());
        assertThatThrownBy(() -> service.update(UUID.randomUUID(), new PlanUpdateRequest("A", null, BigDecimal.ONE,
                BigDecimal.ONE, 1, 1, false, false, false, false, true, 0L)))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
