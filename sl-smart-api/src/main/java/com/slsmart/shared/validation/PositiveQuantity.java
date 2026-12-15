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

/** Quantidade estritamente positiva com até 3 casas decimais. */
@Documented
@Constraint(validatedBy = {})
@DecimalMin(value = "0.001")
@Digits(integer = 11, fraction = 3)
@ReportAsSingleViolation
@Target({ElementType.FIELD, ElementType.PARAMETER, ElementType.RECORD_COMPONENT, ElementType.TYPE_USE})
@Retention(RetentionPolicy.RUNTIME)
public @interface PositiveQuantity {

    String message() default "Informe uma quantidade maior que zero, com até 3 casas decimais.";

    Class<?>[] groups() default {};

    Class<? extends Payload>[] payload() default {};
}
