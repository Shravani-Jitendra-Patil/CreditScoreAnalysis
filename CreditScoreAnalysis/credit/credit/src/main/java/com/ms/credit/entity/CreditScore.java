package com.ms.credit.entity;

import java.time.LocalDateTime;
import jakarta.persistence.*;

@Entity
@Table(name = "credit_scores")
public class CreditScore {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private int id;

    @Column(name = "user_id")
    private int userId;

    @Column(name = "email_id")  // ✅ Add this column
    private String emailId;

    @Column(name = "score")
    private Long score;

    @Column(name = "date")
    private String date;

    @Column(name = "last_updated")
    private LocalDateTime lastUpdated;

    // Constructors
    public CreditScore() {}

    public CreditScore(int userId, String emailId, Long score, String date) {
        this.userId = userId;
        this.emailId = emailId;
        this.score = score;
        this.date = date;
    }

    // Getters and Setters
    public int getId() { return id; }
    public void setId(int id) { this.id = id; }

    public int getUserId() { return userId; }
    public void setUserId(int userId) { this.userId = userId; }

    public String getEmailId() { return emailId; }
    public void setEmailId(String emailId) { this.emailId = emailId; }

    public Long getScore() { return score; }
    public void setScore(Long score) { this.score = score; }

    public String getDate() { return date; }
    public void setDate(String date) { this.date = date; }

    public LocalDateTime getLastUpdated() { return lastUpdated; }
    public void setLastUpdated(LocalDateTime lastUpdated) { this.lastUpdated = lastUpdated; }
}
