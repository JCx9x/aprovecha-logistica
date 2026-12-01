package logistica.juncan.organizations;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.OffsetDateTime;
import java.util.UUID;

/** Persona con cuenta, enlazada a Amazon Cognito por {@code cognito_sub}. Se da de alta en {@link CurrentUserService}. */
@Entity
@Table(name = "users")
public class User {

    @Id
    private UUID id;

    @Column(name = "cognito_sub", nullable = false, unique = true)
    private String cognitoSub;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(name = "full_name", nullable = false)
    private String fullName;

    private String phone;

    @Column(nullable = false)
    private String locale;

    @Column(name = "created_at", nullable = false, insertable = false, updatable = false)
    private OffsetDateTime createdAt;

    protected User() {
    }

    /** Actualiza email y nombre con los del token cuando vienen y han cambiado. */
    void updateProfile(String email, String fullName) {
        if (email != null && !email.equals(this.email)) {
            this.email = email;
            if (this.fullName.endsWith(CurrentUserService.PLACEHOLDER_EMAIL_DOMAIN) && fullName == null) {
                this.fullName = email;
            }
        }
        if (fullName != null && !fullName.equals(this.fullName)) {
            this.fullName = fullName;
        }
    }

    /** Teléfono de contacto; se muestra a la otra parte solo cuando hay reserva (chat, E10-1). */
    void changePhone(String phone) {
        this.phone = phone;
    }

    public UUID getId() { return id; }
    public String getCognitoSub() { return cognitoSub; }
    public String getEmail() { return email; }
    public String getFullName() { return fullName; }
    public String getPhone() { return phone; }
    public String getLocale() { return locale; }
    public OffsetDateTime getCreatedAt() { return createdAt; }
}
