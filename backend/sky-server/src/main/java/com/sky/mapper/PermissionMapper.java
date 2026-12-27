package com.sky.mapper;

import org.apache.ibatis.annotations.Mapper;
import org.apache.ibatis.annotations.Param;
import org.apache.ibatis.annotations.Select;

import java.util.List;

@Mapper
public interface PermissionMapper {

    @Select("SELECT r.role_name FROM sys_role r " +
            "JOIN user_role ur ON ur.role_id = r.id " +
            "WHERE ur.user_id = #{userId}")
    List<String> listRolesByUserId(@Param("userId") Long userId);

    @Select("SELECT p.perm_key FROM permission p " +
            "JOIN role_perm rp ON rp.perm_id = p.id " +
            "JOIN sys_role r ON r.id = rp.role_id " +
            "JOIN user_role ur ON ur.role_id = r.id " +
            "WHERE ur.user_id = #{userId}")
    List<String> listPermissionsByUserId(@Param("userId") Long userId);
}
