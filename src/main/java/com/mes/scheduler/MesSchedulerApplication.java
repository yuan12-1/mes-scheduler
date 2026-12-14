package com.mes.scheduler;

import org.mybatis.spring.annotation.MapperScan;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

/**
 * 箱包 MES · 智能排产模块启动类
 */
@SpringBootApplication
@MapperScan("com.mes.scheduler.mapper")
public class MesSchedulerApplication {

    public static void main(String[] args) {
        SpringApplication.run(MesSchedulerApplication.class, args);
    }
}
