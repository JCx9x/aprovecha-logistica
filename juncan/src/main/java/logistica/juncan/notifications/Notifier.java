package logistica.juncan.notifications;

import java.util.List;
import java.util.UUID;
import logistica.juncan.organizations.MemberRole;
import logistica.juncan.organizations.OrganizationService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.TransactionTemplate;

/**
 * Avisa a una empresa de algo que ha pasado (E10-2): guarda un aviso en la bandeja de cada
 * persona que la gestiona y, en segundo plano, lo manda por email y push según sus preferencias
 * ({@link NotificationDispatcher}). Los conductores no reciben estos avisos: son de gestión
 * (ofertas, cobros). Al conductor se le avisa en persona ({@link #notifyUser}) cuando le
 * asignan un viaje.
 *
 * <p>Se llama desde los escuchadores de eventos, después de confirmarse el cambio, así que guarda
 * en una transacción nueva y nunca deshace la operación que lo provocó.
 */
@Service
public class Notifier {

    private final NotificationStore store;
    private final OrganizationService organizations;
    private final NotificationDispatcher dispatcher;
    private final TransactionTemplate newTransaction;

    Notifier(NotificationStore store, OrganizationService organizations, NotificationDispatcher dispatcher,
            PlatformTransactionManager transactions) {
        this.store = store;
        this.organizations = organizations;
        this.dispatcher = dispatcher;
        this.newTransaction = new TransactionTemplate(transactions);
        this.newTransaction.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    public void notifyOrganization(UUID orgId, NotificationKind kind, String title, String body, String link) {
        List<Long> ids = newTransaction.execute(status -> organizations.members(orgId).stream()
                .filter(m -> m.role() != MemberRole.DRIVER)
                .map(m -> store.insert(m.user().getId(), orgId, kind, title, body, link))
                .toList());
        if (ids != null && !ids.isEmpty()) {
            dispatcher.deliver(ids);
        }
    }

    /** Aviso a una persona concreta (p. ej. el conductor al que asignan un viaje). */
    public void notifyUser(UUID userId, UUID orgId, NotificationKind kind, String title, String body, String link) {
        Long id = newTransaction.execute(status -> store.insert(userId, orgId, kind, title, body, link));
        if (id != null) {
            dispatcher.deliver(List.of(id));
        }
    }
}
