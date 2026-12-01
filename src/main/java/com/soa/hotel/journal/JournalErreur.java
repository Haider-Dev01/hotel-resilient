package com.soa.hotel.journal;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;

import java.time.LocalDateTime;
import java.util.UUID;

@Entity
@Table(name = "journal_erreurs")
public class JournalErreur {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @Column(name = "date_erreur", nullable = false)
    private LocalDateTime dateErreur;

    @Column(name = "code_http", nullable = false)
    private Integer codeHttp;

    @Column(nullable = false, length = 1000)
    private String message;

    protected JournalErreur() {
    }

    public UUID getId() {
        return id;
    }

    public LocalDateTime getDateErreur() {
        return dateErreur;
    }

    public void setDateErreur(LocalDateTime dateErreur) {
        this.dateErreur = dateErreur;
    }

    public Integer getCodeHttp() {
        return codeHttp;
    }

    public void setCodeHttp(Integer codeHttp) {
        this.codeHttp = codeHttp;
    }

    public String getMessage() {
        return message;
    }

    public void setMessage(String message) {
        this.message = message;
    }
}
