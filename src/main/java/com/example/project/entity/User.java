package com.example.project.entity;
import jakarta.persistence.*;
import lombok.*; // Import thư viện Lombok
import java.io.Serializable;

@Entity
@Table(name = "users") // Tránh dùng chữ "user" vì nó là keyword của PostgreSQL
@Getter // Tự động sinh toàn bộ hàm get...()
@Setter // Tự động sinh toàn bộ hàm set...()
@NoArgsConstructor // Tự động sinh Constructor rỗng (Bắt buộc phải có cho JPA)
@AllArgsConstructor // Tự động sinh Constructor full tham số

public class User implements Serializable {
    private static final long serialVersionUID = 1L;
    @Id @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String username;
    private String password;
    private String fullName;
    private String email;
    private String rollNumber; // Mã SV hoặc Mã GV
    private Boolean status;

    // Quan hệ N-1 với Setting (Lấy Role)
    @ManyToOne(fetch = FetchType.EAGER)
    @JoinColumn(name = "role_id")
    private Setting role;

    // Quan hệ N-1 với Setting (Lấy Department)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "department_id")
    private Setting department;
}