package com.example.project;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;

import java.util.TimeZone;

@SpringBootApplication
public class ProjectApplication {

	public static void main(String[] args) {
		// Some PostgreSQL/JDBC setups may derive "TimeZone" from JVM default timezone.
		// If the host uses an invalid timezone name (e.g. "Asia/Saigon"), Hibernate
		// fails during session/DDL initialization.
		TimeZone.setDefault(TimeZone.getTimeZone("Asia/Ho_Chi_Minh"));
		SpringApplication.run(ProjectApplication.class, args);
	}

}
