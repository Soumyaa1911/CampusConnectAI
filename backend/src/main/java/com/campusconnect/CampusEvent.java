package com.campusconnect;
import jakarta.persistence.*;
import java.time.*;
@Entity @Table(name="events")
public class CampusEvent {
 @Id @GeneratedValue(strategy=GenerationType.IDENTITY) public Long id;
 @Column(nullable=false,length=150) public String title;
 @Column(nullable=false) public LocalDate eventDate;
 @Column(nullable=false,length=100) public String pdfStorageName;
 @Column(nullable=false) public LocalDateTime createdAt;
 @Column(nullable=false) public Integer notificationVersion;
}
