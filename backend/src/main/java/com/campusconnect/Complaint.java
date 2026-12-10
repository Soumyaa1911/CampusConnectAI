package com.campusconnect;
import jakarta.persistence.*;
import java.time.*;
@Entity @Table(name="lost_complaints")
public class Complaint {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(nullable=false) public Long studentId;
 @Column(nullable=false,length=150) public String title;
 @Column(nullable=false,length=180) public String location;
 @Column(nullable=false,length=2000) public String description;
 @Column(nullable=false,length=15) public String status;
 @Column(nullable=false) public LocalDateTime createdAt;
 @Column(nullable=false) public LocalDateTime updatedAt;
 public LocalDateTime resolvedAt;
 @Column(nullable=false) public LocalDateTime expiresAt;
}
