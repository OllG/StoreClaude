package com.store.user;

import jakarta.persistence.*;
import java.time.Instant;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.DynamicUpdate;

@Entity
@Table(name = "users")
@Getter
@Setter
@NoArgsConstructor
/* Writes only changed columns, so saving a preference cannot undo a concurrent password reset or deactivation. */
@DynamicUpdate
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    /** Stored lower-cased; used as the login. */
    @Column(nullable = false)
    private String email;

    @Column(name = "password_hash", nullable = false)
    private String passwordHash;

    @Column(name = "first_name", nullable = false)
    private String firstName;

    @Column(name = "last_name", nullable = false)
    private String lastName;

    @Column(nullable = false)
    private String phone = "";

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private Role role = Role.CUSTOMER;

    @Column(nullable = false)
    private boolean active = true;

    /** False until a self-registered customer has followed the emailed link. */
    @Column(name = "email_verified", nullable = false)
    private boolean emailVerified = true;

    @Column(name = "email_changed_at")
    private Instant emailChangedAt;

    /** Set for passwords chosen by someone else; until changed, only the password change is allowed. */
    @Column(name = "must_change_password", nullable = false)
    private boolean mustChangePassword;

    /** Copied into every JWT; tokens with an older value are rejected. */
    @Column(name = "token_version", nullable = false)
    private int tokenVersion;

    @Enumerated(EnumType.STRING)
    @Column(name = "preferred_shipment_method")
    private ShipmentMethod preferredShipmentMethod;

    @Column(name = "last_parcel_locker_code")
    private String lastParcelLockerCode;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    /** Ends every session of this user. */
    public void revokeTokens() {
        tokenVersion++;
    }

    public String fullName() {
        return firstName + " " + lastName;
    }
}
