package com.campusconnect;
import jakarta.persistence.*;
import java.time.*;
@Entity @Table(name="email_notifications")
public class EmailNotice {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(nullable=false) public Long studentId;
 public Long foundItemId;
 public Long reportId;
 public Long eventId;
 @Column(length=150) public String eventTitle;
 public LocalDate eventDate;
 @Column(nullable=false,length=20) public String notificationType;
 @Column(nullable=false,length=20) public String deliveryStatus;
 @Column(nullable=false) public LocalDateTime createdAt;
 public LocalDateTime sentAt;
 @Column(length=300) public String error;
 @Column(nullable=false,unique=true,length=150) public String dedupeKey;
}
