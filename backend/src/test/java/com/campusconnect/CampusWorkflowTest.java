package com.campusconnect;

import com.fasterxml.jackson.databind.*;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.nio.file.*;
import java.time.*;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.context.annotation.Import;
import org.springframework.mail.javamail.JavaMailSenderImpl;
import org.springframework.http.MediaType;
import org.springframework.mail.MailSendException;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;
import static org.junit.jupiter.api.Assertions.*;

@SpringBootTest(properties={
 "spring.datasource.url=jdbc:h2:mem:campus;MODE=MySQL;DB_CLOSE_DELAY=-1",
 "spring.datasource.driver-class-name=org.h2.Driver","spring.datasource.username=sa","spring.datasource.password=",
 "spring.flyway.enabled=true","spring.jpa.hibernate.ddl-auto=validate",
 "app.jwt-secret=local-test-secret-32-characters-long",
 "app.admin-email=admin@example.edu","app.admin-password=AdminTest123",
 "app.mail-enabled=true","app.mail-from=admin@example.edu",
 "app.upload-dir=target/test-uploads","app.job-initial-delay=3600000"
}) @AutoConfigureMockMvc @Import(CampusWorkflowTest.MailTestConfig.class)
class CampusWorkflowTest {
 @Autowired MockMvc mvc; @Autowired ObjectMapper json; @Autowired Jobs jobs;
 @Autowired TransactionTemplate tx; @Autowired EntityManager em;
 @Autowired FakeMail mail;
 static class FakeMail extends JavaMailSenderImpl {
  int calls=0; boolean failNext=true; final java.util.List<SimpleMailMessage> messages=new ArrayList<>();
  @Override public void send(SimpleMailMessage message){calls++;messages.add(new SimpleMailMessage(message));if(failNext){failNext=false;throw new MailSendException("test failure");}}
 }
 @TestConfiguration static class MailTestConfig {
  @Bean @Primary FakeMail fakeMail(){return new FakeMail();}
 }

 ResultActions postJson(String path,String token,Map<String,?> body)throws Exception{
  var req=post("/api"+path).contentType(MediaType.APPLICATION_JSON).content(json.writeValueAsString(body));
  if(token!=null)req.header("Authorization","Bearer "+token);return mvc.perform(req);
 }
 JsonNode read(ResultActions r)throws Exception{return json.readTree(r.andReturn().getResponse().getContentAsString());}
 ResultActions getJson(String path,String token)throws Exception{return mvc.perform(get("/api"+path).header("Authorization","Bearer "+token));}
 String login(String email,String password,String role)throws Exception{return read(postJson("/auth/login",null,Map.of("email",email,"password",password,"role",role)).andExpect(status().isOk())).path("token").asText();}
 Map<String,String> student(String email){return Map.of("role","STUDENT","userType","FACULTY","mobileNumber","5551234567","fullName","Student Test","email",email,"department","AIML","academicYear","4th Year","password","Student123","confirmPassword","Student123");}
 long createReport(String token,String title)throws Exception{return read(postJson("/lost-reports",token,Map.of("title",title,"location","Library","description","Black zipper")).andExpect(status().isCreated())).path("id").asLong();}
 long found(String admin,String title)throws Exception{return read(postJson("/found-items",admin,Map.of("title",title,"location","Library","description","Black zipper","dateFound",LocalDate.now().toString())).andExpect(status().isCreated())).path("id").asLong();}
 @Test void acceptsAllRequestedUserTypes(){
  for(String type:new String[]{"STUDENT","FACULTY","NON_TEACHING_STAFF"})
   assertEquals(type,CampusApi.userType(Map.of("userType",type)));
 }
 @Test void endToEndWorkflow()throws Exception{
  postJson("/auth/register",null,student("123@example.edu")).andExpect(status().isBadRequest());
  Map<String,String> adminRegistration=new HashMap<>(student("public-admin@example.edu"));adminRegistration.put("role","ADMIN");
  postJson("/auth/register",null,adminRegistration).andExpect(status().isBadRequest());
  Map<String,String> invalidRole=new HashMap<>(student("invalid-role@example.edu"));invalidRole.put("userType","ADMIN");
  postJson("/auth/register",null,invalidRole).andExpect(status().isBadRequest());
  Map<String,String> invalidMobile=new HashMap<>(student("invalid-mobile@example.edu"));invalidMobile.put("mobileNumber","555-abc-1234");
  postJson("/auth/register",null,invalidMobile).andExpect(status().isBadRequest());
  Map<String,String> invalidMobileLength=new HashMap<>(student("invalid-mobile-length@example.edu"));invalidMobileLength.put("mobileNumber","12345678901");
  postJson("/auth/register",null,invalidMobileLength).andExpect(status().isBadRequest());
  Map<String,String> invalidDepartment=new HashMap<>(student("invalid-department@example.edu"));invalidDepartment.put("department","BIOLOGY");
  postJson("/auth/register",null,invalidDepartment).andExpect(status().isBadRequest());
  Map<String,String> missingYear=new HashMap<>(student("missing-year@example.edu"));missingYear.put("userType","STUDENT");missingYear.remove("academicYear");
  postJson("/auth/register",null,missingYear).andExpect(status().isBadRequest());
  JsonNode registered=read(postJson("/auth/register",null,student("abc123@example.edu")).andExpect(status().isCreated()));
  assertEquals("FACULTY",registered.path("userType").asText());
  assertEquals("5551234567",registered.path("mobileNumber").asText());
  Map<String,String> faculty=new HashMap<>(student("abc124@example.edu"));faculty.put("userType","FACULTY");faculty.remove("academicYear");
  JsonNode facultyAccount=read(postJson("/auth/register",null,faculty).andExpect(status().isCreated()));
  assertTrue(facultyAccount.path("academicYear").isMissingNode()||facultyAccount.path("academicYear").isNull());
  postJson("/auth/register",null,student("abc123@example.edu")).andExpect(status().isConflict());
  String student=login("abc123@example.edu","Student123","STUDENT");
  String admin=login("admin@example.edu","AdminTest123","ADMIN");
  getJson("/admin/dashboard/stats",student).andExpect(status().isForbidden());
  getJson("/students",student).andExpect(status().isForbidden());
  mvc.perform(get("/api/events")).andExpect(status().isUnauthorized());
  long report=createReport(student,"Blue backpack");
  long item=found(admin,"BLUE BACKPACK");
  getJson("/found-items/"+item+"/matches",admin).andExpect(status().isOk()).andExpect(jsonPath("$[0].score").value(100));
  postJson("/found-items/"+item+"/alert",admin,Map.of()).andExpect(status().isBadRequest());
  postJson("/found-items/"+item+"/confirm-match",admin,Map.of("reportId",report)).andExpect(status().isOk());
  postJson("/lost-reports/"+report+"/alert",admin,Map.of()).andExpect(status().isOk());jobs.deliver();
  getJson("/lost-reports/"+report,student).andExpect(jsonPath("$.status").value("OPEN"));
  getJson("/found-items/"+item+"/notifications",admin).andExpect(jsonPath("$[0].status").value("FAILED"));
  postJson("/found-items/"+item+"/alert",admin,Map.of()).andExpect(status().isOk());jobs.deliver();
  getJson("/lost-reports/"+report,student).andExpect(jsonPath("$.status").value("SOLVED"));
  postJson("/found-items/"+item+"/alert",admin,Map.of()).andExpect(status().isConflict());
  getJson("/admin/dashboard/stats",admin).andExpect(jsonPath("$.solved").value(1));
  createReport(student,"Water bottle");
  long other=found(admin,"Water bottle");
  postJson("/found-items/"+other+"/notify-all",admin,Map.of()).andExpect(status().isBadRequest());
  Map<String,String> unmatchedItem=Map.of("title","Silver thermos","location","Gym","description","Stainless steel bottle","dateFound",LocalDate.now().toString());
  long unmatched=read(postJson("/found-items",admin,unmatchedItem).andExpect(status().isCreated())).path("id").asLong();
  postJson("/found-items/"+unmatched+"/notify-all",admin,Map.of()).andExpect(status().isOk());jobs.deliver();
  postJson("/found-items/"+unmatched+"/notify-all",admin,Map.of()).andExpect(status().isOk());jobs.deliver();
  assertEquals(4,mail.calls);
  assertEquals(Jobs.GENERAL_FOUND_ITEM_MESSAGE,mail.messages.get(2).getText());
  assertEquals(Jobs.GENERAL_FOUND_ITEM_MESSAGE,mail.messages.get(3).getText());
  assertEquals(java.util.Set.of("abc123@example.edu","abc124@example.edu"),java.util.Set.of(mail.messages.get(2).getTo()[0],mail.messages.get(3).getTo()[0]));
  long exp=createReport(student,"Old book");
  tx.executeWithoutResult(s->{Report c=em.find(Report.class,exp);c.createdAt=LocalDateTime.now().minusDays(32);c.expiresAt=c.createdAt.plusDays(30);});
  jobs.cleanup();
  getJson("/lost-reports/expired",admin).andExpect(jsonPath("$[0].id").value(exp));
  getJson("/lost-reports/my",student).andExpect(jsonPath("$[?(@.status=='EXPIRED')].title").value(org.hamcrest.Matchers.hasItem("Old book")));
  assertNull(tx.execute(s->em.find(Report.class,exp)));
  var file=new MockMultipartFile("pdf","event.pdf","application/pdf","%PDF-1.4\n%%EOF".getBytes(StandardCharsets.US_ASCII));
  var badFile=new MockMultipartFile("pdf","bad.pdf","application/pdf","not a PDF".getBytes(StandardCharsets.US_ASCII));
  mvc.perform(multipart("/api/events").file(file).param("title","Tech Fest").param("eventDate",LocalDate.now().plusDays(2).toString()).header("Authorization","Bearer "+student)).andExpect(status().isForbidden());
  mvc.perform(multipart("/api/events").file(badFile).param("title","Tech Fest").param("eventDate",LocalDate.now().plusDays(2).toString()).header("Authorization","Bearer "+admin)).andExpect(status().isBadRequest());
  long event=read(mvc.perform(multipart("/api/events").file(file).param("title","Tech Fest").param("eventDate",LocalDate.now().plusDays(2).toString()).header("Authorization","Bearer "+admin)).andExpect(status().isCreated())).path("id").asLong();
  getJson("/events/"+event+"/pdf",student).andExpect(status().isOk()).andExpect(content().contentType(MediaType.APPLICATION_PDF));
  jobs.deliver();
  assertEquals(6,mail.calls);
  assertTrue(mail.messages.get(4).getSubject().contains("Tech Fest"));
  assertTrue(mail.messages.get(5).getSubject().contains("Tech Fest"));
  assertTrue(mail.messages.get(4).getText().contains("added"));
  assertEquals(java.util.Set.of("abc123@example.edu","abc124@example.edu"),java.util.Set.of(mail.messages.get(4).getTo()[0],mail.messages.get(5).getTo()[0]));
  mvc.perform(multipart("/api/events/"+event).param("title","Tech Fest Updated").param("eventDate",LocalDate.now().plusDays(2).toString()).header("Authorization","Bearer "+admin).with(request->{request.setMethod("PUT");return request;})).andExpect(status().isOk());
  jobs.deliver();
  assertEquals(8,mail.calls);
  assertTrue(mail.messages.get(6).getSubject().contains("Tech Fest Updated"));
  assertTrue(mail.messages.get(6).getText().contains("updated"));
  mvc.perform(multipart("/api/events/"+event).param("title","Tech Fest Updated").param("eventDate",LocalDate.now().plusDays(2).toString()).header("Authorization","Bearer "+admin).with(request->{request.setMethod("PUT");return request;})).andExpect(status().isOk());
  jobs.deliver();
  assertEquals(8,mail.calls);
  assertEquals(2, tx.execute(s -> em.find(CampusEvent.class, event).notificationVersion).intValue());
  assertEquals(4L, tx.execute(s -> em.createQuery("select count(n) from EmailNotice n where n.eventId=:eventId", Long.class).setParameter("eventId", event).getSingleResult()).longValue());
  String storage=tx.execute(s->{CampusEvent e=em.find(CampusEvent.class,event);e.eventDate=LocalDate.now().minusDays(1);return e.pdfStorageName;});
  jobs.cleanup();getJson("/events/"+event+"/pdf",student).andExpect(status().isNotFound());
  assertFalse(Files.exists(Path.of("target/test-uploads",storage)));
  long accountId=read(getJson("/students/me",student)).path("id").asLong();
  mvc.perform(delete("/api/students/"+accountId).header("Authorization","Bearer "+student)).andExpect(status().isForbidden());
  mvc.perform(delete("/api/students/"+accountId).header("Authorization","Bearer "+admin)).andExpect(status().isNoContent());
  getJson("/students/"+accountId,admin).andExpect(status().isNotFound());
 }
}
