package com.carterminal.common;
import java.math.BigInteger;
import org.bouncycastle.crypto.agreement.jpake.*;
public final class PairingSession {
    private final JPAKEParticipant participant;
    private BigInteger secret;
    public PairingSession(String role, String pin) {
        if (!pin.matches("[0-9]{4}")) throw new IllegalArgumentException("Invalid PIN");
        participant = new JPAKEParticipant(role, pin.toCharArray(), JPAKEPrimeOrderGroups.NIST_3072);
    }
    public JPAKERound1Payload start() {
        return participant.createRound1PayloadToSend();
    }
    public JPAKERound2Payload exchange(JPAKERound1Payload remote) {
        participant.validateRound1PayloadReceived(remote);
        return participant.createRound2PayloadToSend();
    }
    public JPAKERound3Payload confirm(JPAKERound2Payload remote) {
        participant.validateRound2PayloadReceived(remote);
        secret = participant.calculateKeyingMaterial();
        return participant.createRound3PayloadToSend(secret);
    }
    public byte[] finish(JPAKERound3Payload remote) throws Exception {
        participant.validateRound3PayloadReceived(remote, secret);
        byte[] key = PairingCrypto.deriveKey(secret);
        secret = null;
        return key;
    }
}
