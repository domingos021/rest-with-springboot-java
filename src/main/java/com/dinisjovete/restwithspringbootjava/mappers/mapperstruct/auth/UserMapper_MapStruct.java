package com.dinisjovete.restwithspringbootjava.mappers.mapperstruct.auth;

import com.dinisjovete.restwithspringbootjava.data.dto.auth.user.UserDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.user.UserInsertDTO;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.user.UserUpdateDTO;
import com.dinisjovete.restwithspringbootjava.data_model.entities.auth.User;
import org.mapstruct.Mapper;
import org.mapstruct.Mapping;
import org.mapstruct.MappingTarget;
import org.mapstruct.ReportingPolicy;

@Mapper(componentModel = "spring", unmappedTargetPolicy = ReportingPolicy.IGNORE)
public interface UserMapper_MapStruct {

    // "enabled" vem de User.isEnabled() (NULL já vira false) e "roles" vem de User.getRoles().
    // A senha não existe no UserDTO, então não sai.
    UserDTO mapEntityToDto(User user);

    // Cadastro: copia email, cpf, fullName e password (o service normaliza e-mail e CPF e aplica o hash).
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "permissions", ignore = true)
    @Mapping(target = "accountNonExpired", ignore = true)
    @Mapping(target = "accountNonLocked", ignore = true)
    @Mapping(target = "credentialsNonExpired", ignore = true)
    @Mapping(target = "enabled", ignore = true)
    User mapDtoToEntity(UserInsertDTO dto);

    // PUT: o UserUpdateDTO só tem fullName, então o resto da entidade fica intacto.
    // Os ignore abaixo travam isso de forma explícita: mesmo que um campo novo seja
    // acrescentado ao UserUpdateDTO no futuro, id, email, cpf, senha, permissões e
    // status da conta nunca são copiados por aqui (a rota /user/v1/me é aberta a
    // qualquer usuário logado).
    @Mapping(target = "id", ignore = true)
    @Mapping(target = "email", ignore = true)
    @Mapping(target = "cpf", ignore = true)
    @Mapping(target = "password", ignore = true)
    @Mapping(target = "permissions", ignore = true)
    @Mapping(target = "accountNonExpired", ignore = true)
    @Mapping(target = "accountNonLocked", ignore = true)
    @Mapping(target = "credentialsNonExpired", ignore = true)
    @Mapping(target = "enabled", ignore = true)
    void updateEntityFromDTO(UserUpdateDTO dto, @MappingTarget User entity);
}