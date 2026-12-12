package com.campusconnect;
import jakarta.persistence.*;
import java.time.*;
import java.util.*;
import java.nio.file.*;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.*;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionTemplate;
import org.slf4j.LoggerFactory;

@Component
public class Jobs {
 static final String GENERAL_FOUND_ITEM_MESSAGE="An item has been found and is available at the administration office. If this item belongs to you, please visit the administration office and collect it. If it is not yours, kindly ignore this notification.";
 @PersistenceContext EntityManager em;
 final TransactionTemplate tx; final JavaMailSender mail; final boolean enabled; final String from; final Path uploads;
 public Jobs(TransactionTemplate tx,JavaMailSender mail,@Value("${app.mail-enabled}")boolean enabled,@Value("${app.mail-from}")String from,@Value("${app.upload-dir}")String uploads){this.tx=tx;this.mail=mail;this.enabled=enabled;this.from=from;this.uploads=Path.of(uploads).toAbsolutePath().normalize();}
 @Scheduled(fixedDelayString="${app.cleanup-delay:60000}",initialDelayString="${app.job-initial-delay:1000}") public void cleanup(){
  tx.executeWithoutResult(s->{
   var now=LocalDateTime.now();
   List<Report> expired=em.createQuery("from Report where status='OPEN' and expiresAt<=:now",Report.class).setParameter("now",now).setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList();
   for(Report c:expired){
    long pending=em.createQuery("select count(n) from EmailNotice n where n.reportId=:id and n.deliveryStatus='SENDING'",Long.class).setParameter("id",c.id).getSingleResult();
    if(pending>0)continue;
    ExpiredReport h=new ExpiredReport();h.id=c.id;h.studentId=c.studentId;h.title=c.title;h.createdAt=c.createdAt;h.expiredAt=c.expiresAt;em.persist(h);
    em.createQuery("update EmailNotice set deliveryStatus='CANCELLED' where reportId=:id and deliveryStatus in ('QUEUED','FAILED')").setParameter("id",c.id).executeUpdate();
    em.createQuery("update FoundItem set reportId=null where reportId=:id and status='UNCLAIMED'").setParameter("id",c.id).executeUpdate();
    em.remove(c);
   }
   var events=em.createQuery("from CampusEvent where eventDate<:today",CampusEvent.class).setParameter("today",LocalDate.now()).setLockMode(LockModeType.PESSIMISTIC_WRITE).getResultList();
   for(CampusEvent e:events){String name=e.pdfStorageName;em.remove(e);org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(new org.springframework.transaction.support.TransactionSynchronization(){public void afterCommit(){try{Files.deleteIfExists(uploads.resolve(name));}catch(Exception ex){LoggerFactory.getLogger(Jobs.class).warn("PDF cleanup failed",ex);}}});}
  });
 }
 record Delivery(Long id,String email,String subject,String text){}
 Delivery claim(Long id){return tx.execute(s->{
   EmailNotice n=em.find(EmailNotice.class,id,LockModeType.PESSIMISTIC_WRITE);
   if(n==null||!n.deliveryStatus.equals("QUEUED"))return null;
   if(n.reportId!=null){Report c=em.find(Report.class,n.reportId,LockModeType.PESSIMISTIC_WRITE);if(c==null||!c.status.equals("OPEN")||!c.expiresAt.isAfter(LocalDateTime.now())){n.deliveryStatus="CANCELLED";return null;}}
   if(!enabled||from.isBlank()){n.deliveryStatus="FAILED";n.error="SMTP is not configured. Set MAIL_ENABLED=true and valid mail settings, restart, then retry.";return null;}
   Account a=em.find(Account.class,n.studentId);FoundItem f=n.foundItemId==null?null:em.find(FoundItem.class,n.foundItemId);n.deliveryStatus="SENDING";
   String subject,text;
   if(n.notificationType.startsWith("EVENT_")){subject=(n.notificationType.equals("EVENT_CREATED")?"New campus event: ":"Campus event updated: ")+n.eventTitle;text="A campus event has been "+(n.notificationType.equals("EVENT_CREATED")?"added":"updated")+".\n\nEvent: "+n.eventTitle+"\nDate: "+n.eventDate+"\n\nCampusConnectAI Administration";}
   else if(n.notificationType.equals("MATCH")){Report c=em.find(Report.class,n.reportId);subject="Good News! Your Lost Item Has Been Found - CampusConnectAI";text="Hello "+a.fullName+",\n\nGood news! Your lost item ("+c.title+") has been found and is with college administration. Please contact them to verify ownership and collect it.\n\nCampusConnectAI Administration";}
   else if(n.notificationType.equals("BROADCAST")){subject="Found Item Alert - CampusConnectAI";text=GENERAL_FOUND_ITEM_MESSAGE;}
   else throw new IllegalStateException("Unsupported email notification type: "+n.notificationType);
   return new Delivery(id,a.email,subject,text);
  });}
 void finish(Long id,boolean success,String error){tx.executeWithoutResult(s->{
  EmailNotice n=em.find(EmailNotice.class,id,LockModeType.PESSIMISTIC_WRITE);if(!"SENDING".equals(n.deliveryStatus))return;
  n.deliveryStatus=success?"SENT":"FAILED";n.error=error;
  if(success){n.sentAt=LocalDateTime.now();if(n.reportId!=null){Report c=em.find(Report.class,n.reportId,LockModeType.PESSIMISTIC_WRITE);FoundItem f=em.find(FoundItem.class,n.foundItemId,LockModeType.PESSIMISTIC_WRITE);if(c!=null&&c.status.equals("OPEN")){c.status="SOLVED";c.resolvedAt=c.updatedAt=LocalDateTime.now();f.status="MATCHED";}}}
 });}
 @Scheduled(fixedDelayString="${app.mail-delay:5000}",initialDelayString="${app.job-initial-delay:1000}") public void deliver(){
  List<Long> ids=tx.execute(s->em.createQuery("select id from EmailNotice where deliveryStatus='QUEUED' order by id",Long.class).setMaxResults(10).getResultList());
  for(Long id:ids){
   Delivery d=claim(id);if(d==null)continue;
   try{SimpleMailMessage msg=new SimpleMailMessage();msg.setFrom(from);msg.setTo(d.email());msg.setSubject(d.subject());msg.setText(d.text());mail.send(msg);}
   catch(MailException e){
    LoggerFactory.getLogger(Jobs.class).error("Email {} failed during SMTP delivery", id, e);
    finish(id,false,"SMTP delivery failed. Check backend logs for details.");
    continue;}
   // If state persistence fails after acceptance, leave SENDING for manual reconciliation, never auto-resend.
   finish(id,true,null);
  }
 }
}
