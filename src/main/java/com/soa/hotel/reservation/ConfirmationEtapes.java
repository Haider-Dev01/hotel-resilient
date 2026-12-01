package com.soa.hotel.reservation;

import com.soa.hotel.chambre.Chambre;
import com.soa.hotel.erreur.ConflitMetierException;
import com.soa.hotel.erreur.DonneesInvalidesException;
import com.soa.hotel.erreur.RessourceIntrouvableException;
import com.soa.hotel.erreur.ServiceIndisponibleException;
import com.soa.hotel.journal.JournalService;
import com.soa.hotel.paiement.CalculateurMontant;
import com.soa.hotel.paiement.dto.ResultatPaiement;
import com.soa.hotel.reservation.dto.ReservationResponse;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;

@Service
public class ConfirmationEtapes {

    private final ReservationRepository reservationRepository;
    private final CalculateurMontant calculateurMontant;
    private final ReservationService reservationService;
    private final JournalService journalService;

    public ConfirmationEtapes(
            ReservationRepository reservationRepository,
            CalculateurMontant calculateurMontant,
            ReservationService reservationService,
            JournalService journalService
    ) {
        this.reservationRepository = reservationRepository;
        this.calculateurMontant = calculateurMontant;
        this.reservationService = reservationService;
        this.journalService = journalService;
    }

    @Transactional(readOnly = true)
    public ContexteConfirmation preparer(UUID reservationId) {
        ReservationHotel reservation = charger(reservationId);
        if (!reservation.getStatut().peutAllerVers(StatutReservation.CONFIRMEE)) {
            throw new ConflitMetierException("Opération impossible dans ce statut");
        }
        Chambre chambre = reservation.getChambre();
        return new ContexteConfirmation(
                calculateurMontant.calculer(
                        chambre.getPrixNuit(),
                        reservation.getQuantite(),
                        reservation.getDateArrivee(),
                        reservation.getDateDepart()
                )
        );
    }

    @Transactional(readOnly = true)
    public boolean estAnnulee(UUID reservationId) {
        return charger(reservationId).getStatut() == StatutReservation.ANNULEE;
    }

    @Transactional(readOnly = true)
    public ContexteAnnulation preparerAnnulation(UUID reservationId) {
        ReservationHotel reservation = charger(reservationId);
        if (reservation.getStatut() == StatutReservation.ANNULEE) {
            return new ContexteAnnulation(true, reservation.getPaiementId(), ReservationMapper.toResponse(reservation));
        }
        if (!reservation.getStatut().peutAllerVers(StatutReservation.ANNULEE)) {
            throw new ConflitMetierException("Opération impossible dans ce statut");
        }
        return new ContexteAnnulation(false, reservation.getPaiementId(), null);
    }

    @Transactional
    public ReservationResponse finaliser(UUID reservationId, ResultatPaiement resultat) {
        ReservationHotel reservation = charger(reservationId);
        if (reservation.getStatut() == StatutReservation.ANNULEE) {
            return ReservationMapper.toResponse(reservation);
        }
        if (reservation.getStatut() != StatutReservation.EN_ATTENTE) {
            throw new ConflitMetierException("Opération impossible dans ce statut");
        }
        if (resultat instanceof ResultatPaiement.Accepte accepte) {
            reservation.setStatut(StatutReservation.CONFIRMEE);
            reservation.setPaiementId(accepte.paiementId());
            return ReservationMapper.toResponse(reservation);
        }
        if (resultat instanceof ResultatPaiement.Refuse) {
            throw new ConflitMetierException("Paiement refusé, réservation non confirmée");
        }
        if (resultat instanceof ResultatPaiement.Invalide invalide) {
            throw new DonneesInvalidesException(invalide.message());
        }
        if (resultat instanceof ResultatPaiement.Indisponible indisponible) {
            throw new ServiceIndisponibleException(indisponible.status(), indisponible.msg());
        }
        if (resultat instanceof ResultatPaiement.DejaPaye) {
            throw new ConflitMetierException("Paiement refusé, réservation non confirmée");
        }
        throw new ServiceIndisponibleException(
                org.springframework.http.HttpStatus.SERVICE_UNAVAILABLE,
                "Service temporairement indisponible"
        );
    }

    @Transactional
    public ReservationResponse finaliserAnnulation(UUID reservationId, ResultatPaiement remboursement) {
        ReservationResponse reponse = reservationService.annuler(reservationId);
        if (remboursement instanceof ResultatPaiement.Indisponible indisponible) {
            journalService.enregistrer(
                    indisponible.status().value(),
                    "PATCH /api/paiements/{id}/remboursement — " + indisponible.msg()
            );
            return reponse.avecAvertissement("Remboursement impossible, traitement manuel requis");
        }
        return reponse;
    }

    private ReservationHotel charger(UUID id) {
        return reservationRepository.findById(id)
                .orElseThrow(() -> new RessourceIntrouvableException("Ressource introuvable"));
    }
}
