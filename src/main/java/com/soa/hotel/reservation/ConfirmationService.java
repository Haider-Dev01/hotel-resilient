package com.soa.hotel.reservation;

import com.soa.hotel.paiement.PaiementClient;
import com.soa.hotel.paiement.dto.ResultatPaiement;
import com.soa.hotel.reservation.dto.ReservationResponse;
import org.springframework.stereotype.Service;

import java.util.UUID;

@Service
public class ConfirmationService {

    private final ConfirmationEtapes confirmationEtapes;
    private final PaiementClient paiementClient;
    private final ReservationService reservationService;

    public ConfirmationService(
            ConfirmationEtapes confirmationEtapes,
            PaiementClient paiementClient,
            ReservationService reservationService
    ) {
        this.confirmationEtapes = confirmationEtapes;
        this.paiementClient = paiementClient;
        this.reservationService = reservationService;
    }

    public ReservationResponse confirmer(UUID reservationId) {
        ContexteConfirmation ctx = confirmationEtapes.preparer(reservationId);

        ResultatPaiement resultat = paiementClient.payer(reservationId, ctx.montant());
        if (resultat instanceof ResultatPaiement.DejaPaye) {
            resultat = paiementClient.rechercherPaiementAccepte(reservationId);
        }

        if (confirmationEtapes.estAnnulee(reservationId) && resultat instanceof ResultatPaiement.Accepte accepte) {
            ResultatPaiement remboursement = paiementClient.rembourser(accepte.paiementId());
            return confirmationEtapes.finaliserAnnulation(reservationId, remboursement);
        }

        return confirmationEtapes.finaliser(reservationId, resultat);
    }

    public ReservationResponse annulerAvecRemboursement(UUID reservationId) {
        ContexteAnnulation ctx = confirmationEtapes.preparerAnnulation(reservationId);
        if (ctx.dejaAnnulee()) {
            return ctx.snapshot();
        }
        if (ctx.paiementId() == null) {
            return reservationService.annuler(reservationId);
        }
        ResultatPaiement remboursement = paiementClient.rembourser(ctx.paiementId());
        return confirmationEtapes.finaliserAnnulation(reservationId, remboursement);
    }
}
