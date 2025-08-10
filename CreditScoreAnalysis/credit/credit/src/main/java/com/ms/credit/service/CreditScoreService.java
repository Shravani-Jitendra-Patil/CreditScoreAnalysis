package com.ms.credit.service;

import org.springframework.scheduling.annotation.Scheduled;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import com.ms.credit.dto.CreditScoreDTO;
import com.ms.credit.dto.NotificationDTO;
import com.ms.credit.dto.ScoreHistoryDTO;
import com.ms.credit.entity.CreditScore;
import com.ms.credit.repository.CreditScoreRepository;
import com.ms.credit.client.UserManagementClient;
import com.ms.credit.service.EmailService;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.data.redis.core.RedisTemplate;
import reactor.core.publisher.Mono;
import jakarta.mail.MessagingException;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.Collectors;

/**
 * Provides business logic related to credit scores, handling interactions with persistence, caching, messaging, and notifications.
 */
@Service
public class CreditScoreService {

    @Autowired
    private CreditScoreRepository creditScoreRepository;

    @Autowired
    private KafkaTemplate<String, Object> kafkaTemplate;

    @Autowired
    private RedisTemplate<String, Object> redisTemplate;

    @Autowired
    private UserManagementClient userManagementClient;

    @Autowired
    private EmailService emailService;

    private static final Logger logger = LogManager.getLogger(CreditScoreService.class);
    private static final String CREDIT_SCORE_UPDATE = "credit-score-updates";

    public CreditScoreDTO getCreditScoreByEmailId(int userId) {
        String emailId = userManagementClient.getUserDetails(userId).block();
        CreditScore creditScore = (CreditScore) redisTemplate.opsForValue().get(emailId);
        if (creditScore == null) {
            logger.info("Fetching from DB");
            creditScore = creditScoreRepository.findTopByEmailIdOrderByDateDesc(emailId);
        } else {
            logger.info("Fetched from Redis");
        }
        sendToKafka(creditScore.getScore(), emailId);
        return convertToDTO(creditScore);
    }

    private void sendToKafka(Long score, String emailId) {
        NotificationDTO message = new NotificationDTO(score, emailId);
        kafkaTemplate.send(CREDIT_SCORE_UPDATE, message);
    }

    public CreditScoreDTO getCreditScoreByUserId(int userId) {
        CreditScore creditScore = creditScoreRepository.findTopByUserIdOrderByDateDesc(userId);
        return convertToDTO(creditScore);
    }

    public CreditScoreDTO calculateCreditScore(CreditScoreDTO creditScoreDTO) {
        String emailId = userManagementClient.getUserDetails(creditScoreDTO.getUserId()).block();
        redisTemplate.opsForValue().set(emailId, convertToEntity(creditScoreDTO));
        CreditScore creditScore = creditScoreRepository.save(convertToEntity(creditScoreDTO));
        return convertToDTO(creditScore);
    }

    public CreditScoreDTO updateCreditScore(int userId, CreditScoreDTO creditScoreDTO) {
        CreditScore existingScore = creditScoreRepository.findTopByUserIdOrderByDateDesc(userId);
        if (existingScore == null) {
            throw new IllegalArgumentException("Credit score not found");
        }

        existingScore.setScore(creditScoreDTO.getScore());
        existingScore.setDate(creditScoreDTO.getDate());
        existingScore = creditScoreRepository.save(existingScore);

        // Trigger email alert if score is low
        if (existingScore.getScore() < 600) {
            String emailId = userManagementClient.getUserDetails(userId).block();
            String html = "<h3>Credit Score Alert</h3>" +
                          "<p>Dear User,</p>" +
                          "<p>Your updated credit score is <strong>" + existingScore.getScore() + "</strong>.</p>" +
                          "<p>Please review your financial activity.</p>";

            try {
                emailService.sendHtmlEmail(emailId, "⚠️ Credit Score Alert", html);
                logger.info("Low score alert email sent to {}", emailId);
            } catch (MessagingException e) {
                logger.error("Failed to send email to {}: {}", emailId, e.getMessage());
            }
        }

        return convertToDTO(existingScore);
    }

    public void deleteCreditScoreByUserId(int userId) {
        creditScoreRepository.deleteByUserId(userId);
    }

    public List<ScoreHistoryDTO> getCreditScoreHistoryByUserId(int userId) {
        List<CreditScore> scoreHistory = creditScoreRepository.findByUserId(userId);
        return scoreHistory.stream().map(this::convertToScoreHistoryDTO).collect(Collectors.toList());
    }

    public List<CreditScoreDTO> calculateBatchCreditScores(List<CreditScoreDTO> creditScoresDTOs) {
        List<CreditScore> scores = creditScoresDTOs.stream().map(this::convertToEntity).collect(Collectors.toList());
        creditScoreRepository.saveAll(scores);
        return scores.stream().map(this::convertToDTO).collect(Collectors.toList());
    }

    public double getAverageCreditScore() {
        return creditScoreRepository.findAll().stream().mapToLong(CreditScore::getScore).average().orElse(Double.NaN);
    }

    public void refreshCreditScores() {
        List<CreditScore> scores = creditScoreRepository.findAll();
        scores.forEach(score -> score.setScore(score.getScore() + 1));
        creditScoreRepository.saveAll(scores);
    }

    private CreditScoreDTO convertToDTO(CreditScore creditScore) {
        return new CreditScoreDTO(creditScore.getUserId(), creditScore.getScore(), creditScore.getDate());
    }

    private CreditScore convertToEntity(CreditScoreDTO creditScoreDTO) {
        CreditScore creditScore = new CreditScore();
        creditScore.setUserId(creditScoreDTO.getUserId());
        creditScore.setScore(creditScoreDTO.getScore());
        creditScore.setDate(creditScoreDTO.getDate());
        return creditScore;
    }

    private ScoreHistoryDTO convertToScoreHistoryDTO(CreditScore creditScore) {
        ScoreHistoryDTO scoreHistoryDTO = new ScoreHistoryDTO();
        scoreHistoryDTO.setUserId(creditScore.getUserId());
        ScoreHistoryDTO.CreditScoreDetails details = new ScoreHistoryDTO.CreditScoreDetails();
        details.setScore(creditScore.getScore());
        details.setDate(creditScore.getDate());
        scoreHistoryDTO.setScores(List.of(details));
        return scoreHistoryDTO;
    }

    public List<CreditScoreDTO> fetchScoresUpdatedMoreThan24HoursAgo() {
        LocalDateTime twentyFourHoursAgo = LocalDateTime.now().minusHours(24);
        List<CreditScore> scores = creditScoreRepository.findByLastUpdatedBefore(twentyFourHoursAgo);
        return scores.stream().map(this::convertToDTO).collect(Collectors.toList());
    }
}
