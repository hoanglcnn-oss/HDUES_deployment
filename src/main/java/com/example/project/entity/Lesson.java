package com.example.project.entity;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "lesson")
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
public class Lesson {
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;
    private String title;
    
    @Column(columnDefinition = "TEXT")
    private String description;

    @Column(name = "overview_video_url")
    private String overviewVideoUrl;

    @Column(nullable = false, columnDefinition = "INTEGER DEFAULT 1")
    private Integer lessonOrder = 1;
    private Boolean status;

    @ManyToOne
    @JoinColumn(name = "subject_id")
    private Subject subject;

    @OneToMany(mappedBy = "lesson", cascade = CascadeType.ALL)
    private java.util.List<Material> materials = new java.util.ArrayList<>();
}