package com.dinisjovete.restwithspringbootjava.config.hateoas.auth;

import com.dinisjovete.restwithspringbootjava.controllers.auth.UserController;
import com.dinisjovete.restwithspringbootjava.data.dto.auth.user.UserDTO;
import org.springframework.stereotype.Component;

import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.linkTo;
import static org.springframework.hateoas.server.mvc.WebMvcLinkBuilder.methodOn;

/*
 * Adiciona os links HATEOAS ao UserDTO. Fica fora do Controller para que
 * findById, findAll, create e update montem os links do mesmo jeito.
 */
@Component
public class UserHateoasAssembler {

    public UserDTO addLinks(UserDTO dto) {
        dto.add(linkTo(methodOn(UserController.class).findById(dto.getId())).withSelfRel());
        dto.add(linkTo(UserController.class).withRel("users")); // coleção: GET /user/v1
        return dto;
    }
}