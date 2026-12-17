package com.personalfinance;

import org.springframework.boot.SpringApplication;

public class TestPersonalFinanceApplication {

    public static void main(String[] args) {
        SpringApplication.from(PersonalFinanceApplication::main).with(TestcontainersConfiguration.class).run(args);
    }

}
