package com.campusconnect;
import jakarta.persistence.*;
import java.time.*;
@Entity @Table(name="accounts")
public class Account {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(nullable=false,length=120) public String fullName;
 @Column(nullable=false,unique=true,length=190) public String email;
 @Column(nullable=false,length=100) public String password;
 @Column(length=100) public String department;
 @Column(length=30) public String academicYear;
 @Column(name="user_type",length=30) public String userType;
 @Column(name="mobile_number",length=25) public String mobileNumber;
 @Column(nullable=false,length=15) public String role;
 @Column(nullable=false) public LocalDateTime createdAt;
}
