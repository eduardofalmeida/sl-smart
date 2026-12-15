package com.slsmart.identity.controller;

import com.slsmart.identity.dto.ResetPasswordRequest;
import com.slsmart.identity.dto.UserCreateRequest;
import com.slsmart.identity.dto.UserFilter;
import com.slsmart.identity.dto.UserResponse;
import com.slsmart.identity.dto.UserUpdateRequest;
import com.slsmart.identity.service.UserService;
import com.slsmart.shared.dto.StatusChangeRequest;
import com.slsmart.shared.web.PageResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import java.net.URI;
import java.util.UUID;
import org.springdoc.core.annotations.ParameterObject;
import org.springframework.data.domain.Pageable;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/users")
@Tag(name = "Usuários", description = "Usuários da empresa, papéis, permissões individuais e lojas acessíveis")
@PreAuthorize("hasAuthority('USERS_MANAGE')")
public class UserController {

    private final UserService userService;

    public UserController(UserService userService) {
        this.userService = userService;
    }

    @GetMapping
    @Operation(summary = "Listar usuários", description = "Ordenação: fullName, email, createdAt, status.")
    public PageResponse<UserResponse> list(@Valid @ParameterObject UserFilter filter,
                                           @ParameterObject Pageable pageable) {
        return userService.list(filter, pageable);
    }

    @GetMapping("/{id}")
    @Operation(summary = "Consultar usuário")
    public UserResponse get(@PathVariable UUID id) {
        return userService.get(id);
    }

    @PostMapping
    @Operation(summary = "Cadastrar usuário", description = "A senha informada é provisória (troca obrigatória). "
            + "Não é possível conceder papéis, permissões ou lojas acima das do usuário que cadastra.")
    public ResponseEntity<UserResponse> create(@Valid @RequestBody UserCreateRequest request) {
        UserResponse created = userService.create(request);
        return ResponseEntity.created(URI.create("/api/v1/users/" + created.id())).body(created);
    }

    @PutMapping("/{id}")
    @Operation(summary = "Atualizar usuário", description = "Alterações de acesso valem a partir da próxima "
            + "renovação de sessão (até 15 minutos).")
    public UserResponse update(@PathVariable UUID id, @Valid @RequestBody UserUpdateRequest request) {
        return userService.update(id, request);
    }

    @PostMapping("/{id}/activate")
    @Operation(summary = "Ativar usuário")
    public UserResponse activate(@PathVariable UUID id) {
        return userService.activate(id);
    }

    @PostMapping("/{id}/deactivate")
    @Operation(summary = "Desativar usuário", description = "Encerra as sessões do usuário.")
    public UserResponse deactivate(@PathVariable UUID id,
                                   @Valid @RequestBody(required = false) StatusChangeRequest request) {
        return userService.deactivate(id, request == null ? null : request.reason());
    }

    @PostMapping("/{id}/reset-password")
    @Operation(summary = "Redefinir senha", description = "Define uma senha provisória e encerra as sessões.")
    public UserResponse resetPassword(@PathVariable UUID id, @Valid @RequestBody ResetPasswordRequest request) {
        return userService.resetPassword(id, request.newPassword());
    }
}
