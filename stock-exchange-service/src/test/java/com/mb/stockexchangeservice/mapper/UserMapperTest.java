package com.mb.stockexchangeservice.mapper;

import com.mb.stockexchangeservice.api.request.ApiUserRequest;
import com.mb.stockexchangeservice.api.response.ApiUserResponse;
import com.mb.stockexchangeservice.base.BaseUnitTest;
import com.mb.stockexchangeservice.data.entity.User;
import org.junit.jupiter.api.Test;
import org.mapstruct.factory.Mappers;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class UserMapperTest extends BaseUnitTest {

    UserMapper userMapper = Mappers.getMapper(UserMapper.class);

    @Test
    void map_UserToApiUserResponse_ShouldSucceed() {
        // Arrange
        User user = getUser();

        // Act
        ApiUserResponse result = userMapper.map(user);

        // Assertions
        assertEquals(user.getFirstName(), result.getFirstName());
        assertEquals(user.getUsername(), result.getUsername());
        assertEquals(user.getEmail(), result.getEmail());
    }

    @Test
    void map_ListOfUserToListOfApiUserResponse_ShouldSucceed() {
        // Arrange
        List<User> apiUserRequest = List.of(getUser());

        // Act
        List<ApiUserResponse> result = userMapper.map(apiUserRequest);

        // Assertions
        assertEquals(apiUserRequest.getFirst().getFirstName(), result.getFirst().getFirstName());
        assertEquals(apiUserRequest.getFirst().getUsername(), result.getFirst().getUsername());
        assertEquals(apiUserRequest.getFirst().getEmail(), result.getFirst().getEmail());
    }

    @Test
    void map_ApiUserRequestToUser_ShouldSucceed() {
        // Arrange
        ApiUserRequest apiUserRequest = getApiUserRequest();

        // Act
        User result = userMapper.map(apiUserRequest);

        // Assertions
        assertEquals(apiUserRequest.getEmail(), result.getEmail());
        assertEquals(apiUserRequest.getUsername(), result.getUsername());
        assertEquals(apiUserRequest.getPhoneNumber(), result.getPhoneNumber());
    }

    @Test
    void map_UserWithPaginationToApiUserResponsePagination_ShouldSucceed() {
        // Arrange
        List<User> users = List.of(getUser());

        final Page<User> userPage = new PageImpl<>(users, Pageable.ofSize(10), users.size());

        // Act
        Page<ApiUserResponse> result = userMapper.map(userPage);

        // Assertions
        assertEquals(userPage.getSize(), result.getSize());
        assertEquals(userPage.getContent().getFirst().getId(), result.getContent().getFirst().getId());
        assertEquals(userPage.getContent().getFirst().getEmail(), result.getContent().getFirst().getEmail());
        assertEquals(userPage.getContent().getFirst().getUsername(), result.getContent().getFirst().getUsername());
    }
}
