package com.soa.hotel.journal;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDateTime;

@Service
public class JournalService {

    private static final Logger log = LoggerFactory.getLogger(JournalService.class);
    private static final int MESSAGE_MAX = 1000;

    private final JournalRepository journalRepository;

    public JournalService(JournalRepository journalRepository) {
        this.journalRepository = journalRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void enregistrer(int codeHttp, String message) {
        try {
            String texte = message == null ? "" : message;
            if (texte.length() > MESSAGE_MAX) {
                texte = texte.substring(0, MESSAGE_MAX);
            }
            JournalErreur entree = new JournalErreur();
            entree.setDateErreur(LocalDateTime.now());
            entree.setCodeHttp(codeHttp);
            entree.setMessage(texte);
            journalRepository.save(entree);
        } catch (Exception e) {
            log.error("Échec d'écriture du journal", e);
        }
    }

    @Transactional(readOnly = true)
    public Page<JournalErreur> lister(Integer codeHttp, Pageable pageable) {
        Specification<JournalErreur> spec = Specification.where(JournalSpecifications.avecCodeHttp(codeHttp));
        return journalRepository.findAll(spec, pageable);
    }

    @Transactional
    public void vider() {
        journalRepository.deleteAll();
    }
}
