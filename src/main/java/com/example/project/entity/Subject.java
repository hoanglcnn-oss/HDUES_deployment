package com.example.project.entity;

import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import lombok.*;

import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "subjects")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Subject {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotBlank(message = "Subject ID is required.")
    @Pattern(
            regexp = "^[A-Za-z0-9_-]+$",
            message = "Subject ID only allows letters, numbers, hyphens, and underscores."
    )
    @Column(unique = true, nullable = false)
    private String code;

    @NotBlank(message = "Subject name is required.")
    private String name;
    private String description;
    private Boolean status;

    private Integer semesterIndex;

    private Integer displayOrder;

    @ManyToOne
    @JoinColumn(name = "major_id")
    private Setting major;

    @OneToMany(mappedBy = "subject", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<Lesson> lessons = new ArrayList<>();
}