package com.example.train_booking;

import org.springframework.boot.SpringApplication;

public class TestTrainBookingApplication {

	public static void main(String[] args) {
		SpringApplication.from(TrainBookingApplication::main).with(TestcontainersConfiguration.class).run(args);
	}

}
