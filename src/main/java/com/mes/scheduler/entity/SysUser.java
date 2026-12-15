package com.mes.scheduler.entity;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

/** 系统用户：登录与角色（ADMIN / PLANNER / WORKER）。 */
@Data
@TableName("sys_user")
public class SysUser {
    @TableId(type = IdType.AUTO)
    private Long id;
    private String username;
    private String passwordHash;
    private String displayName;
    /** ADMIN 管理员 / PLANNER 排产员 / WORKER 操作工 */
    private String role;
    /** 绑定的员工号（工人账号用于数据隔离，如 E001） */
    private String employeeNo;
    private Integer status;
}
