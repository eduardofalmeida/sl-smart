package com.slsmart.shared.validation;

import jakarta.validation.Constraint;
import jakarta.validation.Payload;
import jakarta.validation.ReportAsSingleViolation;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import java.lang.annotation.Documented;
import java.lang.annotation.ElementType;
import java.lang.annotation.Retention;
import java.lang.annotation.RetentionPolicy;
import java.lang.annotation.Target;

/** Valor monetário não negativo com até 2 casas decimais (compatível com {@code numeric(12,2)}). */
@Documented
@Constraint(validatedBy = {})
@DecimalMin("0.00")
@Digits(integer = 10, fraction = 2)
@ReportAsSingleViolation
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
public @interface Money {

    String message() default "Informe um valor não negativo com até 2 casas decimais.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
