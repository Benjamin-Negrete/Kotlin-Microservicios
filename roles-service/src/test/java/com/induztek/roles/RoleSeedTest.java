package com.induztek.roles;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class RoleSeedTest {
    @Test
    void createsTheFourBaseRolesWhenTheyDoNotExist() throws Exception {
        RoleRepository roles = mock(RoleRepository.class);
        when(roles.findByCode(any())).thenReturn(Optional.empty());

        new RoleSeed().seedRoles(roles).run(null);

        ArgumentCaptor<RoleEntity> saved = ArgumentCaptor.forClass(RoleEntity.class);
        verify(roles, times(4)).save(saved.capture());
        assertEquals(
                java.util.List.of("FIELD_TECHNICIAN", "TEST_ENGINEER", "ADMIN", "CLIENT"),
                saved.getAllValues().stream().map(RoleEntity::getCode).toList());
    }

    @Test
    void doesNotDuplicateRolesThatAlreadyExist() throws Exception {
        RoleRepository roles = mock(RoleRepository.class);
        when(roles.findByCode(any())).thenReturn(Optional.of(new RoleEntity("1", "ADMIN", "Admin", "d")));

        new RoleSeed().seedRoles(roles).run(null);

        verify(roles, never()).save(any());
    }
}
