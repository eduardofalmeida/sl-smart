package com.slsmart.identity.service;

import com.slsmart.shared.exception.ApiException;
import com.slsmart.shared.exception.ErrorCode;
import com.slsmart.shared.exception.ErrorDetail;
import java.util.List;
import java.util.Locale;
import org.springframework.stereotype.Component;

/** Política mínima de senhas: 10 a 128 caracteres, com letras e números, diferente do e-mail. */
@Component
public class PasswordPolicy {

    static final int MIN_LENGTH = 10;
    static final int MAX_LENGTH = 128;

    public void validate(String password, String email, String field) {
        String problem = check(password, email);
        if (problem != null) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "A senha não atende aos requisitos.",
                    List.of(new ErrorDetail(field, problem, "PasswordPolicy")));
        }
    }

    static String check(String password, String email) {
        if (password == null || password.length() < MIN_LENGTH || password.length() > MAX_LENGTH) {
            return "A senha deve ter entre " + MIN_LENGTH + " e " + MAX_LENGTH + " caracteres.";
        }
        if (password.chars().noneMatch(Character::isLetter) || password.chars().noneMatch(Character::isDigit)) {
            return "A senha deve conter letras e números.";
        }
        if (password.chars().distinct().count() < 4) {
            return "A senha é muito previsível.";
        }
        String emailName = email == null ? "" : email.split("@")[0].toLowerCase(Locale.ROOT);
        if (emailName.length() >= 4 && password.toLowerCase(Locale.ROOT).contains(emailName)) {
            return "A senha não pode conter o seu e-mail.";
        }
        return null;
    }
}
