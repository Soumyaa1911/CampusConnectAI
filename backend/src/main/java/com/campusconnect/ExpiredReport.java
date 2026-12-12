package com.campusconnect;
import jakarta.persistence.*;
import java.time.*;
@Entity @Table(name="expired_reports")
public class ExpiredReport {
 @Id  public Long id;
 @Column(nullable=false) public Long studentId;
 @Column(nullable=false,length=150) public String title;
 @Column(nullable=false) public LocalDateTime createdAt;
 @Column(nullable=false) public LocalDateTime expiredAt;
}
