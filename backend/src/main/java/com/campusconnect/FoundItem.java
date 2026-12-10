package com.campusconnect;
import jakarta.persistence.*;
import java.time.*;
@Entity @Table(name="found_items")
public class FoundItem {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(nullable=false,length=150) public String title;
 @Column(nullable=false,length=180) public String location;
 @Column(nullable=false,length=2000) public String description;
 @Column(nullable=false) public LocalDate dateFound;
 @Column(nullable=false,length=20) public String status;
 @Column(nullable=false) public LocalDateTime createdAt;
 @Column(unique=true) public Long complaintId;
}
