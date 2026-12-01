package logistica.juncan.settings;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import logistica.juncan.bookings.CancellationPolicy;
import logistica.juncan.organizations.CurrentUserService;
import logistica.juncan.organizations.OrganizationService;
import logistica.juncan.settings.SettingsDtos.SettingResponse;
import logistica.juncan.settings.SettingsDtos.SettingsResponse;
import logistica.juncan.shared.BusinessRuleException;
import logistica.juncan.shared.ForbiddenException;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Ajustes de la plataforma ({@link Setting}): el valor guardado por el operador en
 * {@code platform_settings} o, si no hay, el de las propiedades. Se leen de la base de datos en
 * cada uso, así que un cambio vale al momento en todas las instancias. Solo el operador los ve y
 * los cambia; los demás módulos los leen con {@link #integer} y {@link #decimal}.
 */
@Service
@Transactional(readOnly = true)
public class SettingsService {

    private final PlatformSettingRepository repository;
    private final Environment environment;
    private final OrganizationService organizations;
    private final CurrentUserService currentUser;

    public SettingsService(PlatformSettingRepository repository, Environment environment,
            OrganizationService organizations, CurrentUserService currentUser) {
        this.repository = repository;
        this.environment = environment;
        this.organizations = organizations;
        this.currentUser = currentUser;
    }

    public BigDecimal decimal(Setting setting) {
        return repository.findById(setting.key()).map(PlatformSetting::getValue)
                .orElseGet(() -> defaultValue(setting));
    }

    public int integer(Setting setting) {
        return decimal(setting).intValueExact();
    }

    /** Política de cancelación con los ajustes actuales. */
    public CancellationPolicy cancellationPolicy() {
        Map<String, PlatformSetting> saved = saved();
        return new CancellationPolicy(value(Setting.CANCELLATION_FREE_HOURS, saved).intValueExact(),
                value(Setting.CANCELLATION_LATE_FEE_PERCENT, saved));
    }

    public SettingsResponse list() {
        requireOperator();
        return toResponse(saved());
    }

    /** Cambia los ajustes indicados, todos o ninguno: si uno no vale, no se guarda nada. */
    @Transactional
    public SettingsResponse update(Map<String, BigDecimal> values) {
        requireOperator();
        List<String> unknown = values.keySet().stream().filter(k -> Setting.fromKey(k) == null).toList();
        if (!unknown.isEmpty()) {
            throw new BusinessRuleException("Ajuste desconocido: " + String.join(", ", unknown));
        }
        values.forEach((key, value) -> {
            if (value != null) {
                check(Setting.fromKey(key), value);
            }
        });
        var user = currentUser.currentUserId();
        values.forEach((key, value) -> {
            if (value == null) {
                repository.findById(key).ifPresent(repository::delete);
            } else {
                PlatformSetting row = repository.findById(key).orElseGet(() -> new PlatformSetting(key));
                row.change(value, user);
                repository.save(row);
            }
        });
        repository.flush();
        return toResponse(saved());
    }

    private SettingsResponse toResponse(Map<String, PlatformSetting> saved) {
        List<SettingResponse> list = new ArrayList<>();
        for (Setting s : Setting.values()) {
            PlatformSetting row = saved.get(s.key());
            list.add(new SettingResponse(s.key(), plain(value(s, saved)), plain(defaultValue(s)), s.min(), s.max(),
                    s.decimal(), row == null ? null : row.getUpdatedAt()));
        }
        return new SettingsResponse(list);
    }

    private Map<String, PlatformSetting> saved() {
        return repository.findAll().stream().collect(Collectors.toMap(PlatformSetting::getKey, Function.identity()));
    }

    private BigDecimal value(Setting s, Map<String, PlatformSetting> saved) {
        PlatformSetting row = saved.get(s.key());
        return row != null ? row.getValue() : defaultValue(s);
    }

    private BigDecimal defaultValue(Setting s) {
        return new BigDecimal(environment.getProperty(s.property(), s.defaultValue()).trim());
    }

    private static void check(Setting s, BigDecimal value) {
        if (value.compareTo(s.min()) < 0 || value.compareTo(s.max()) > 0) {
            throw new BusinessRuleException("%s tiene que estar entre %s y %s".formatted(s.label(),
                    s.min().toPlainString(), s.max().toPlainString()));
        }
        int scale = value.stripTrailingZeros().scale();
        if (scale > (s.decimal() ? 2 : 0)) {
            throw new BusinessRuleException(s.decimal() ? s.label() + " admite como mucho dos decimales"
                    : s.label() + " tiene que ser un número entero");
        }
    }

    private static BigDecimal plain(BigDecimal value) {
        BigDecimal stripped = value.stripTrailingZeros();
        return stripped.scale() < 0 ? stripped.setScale(0) : stripped;
    }

    private void requireOperator() {
        if (!organizations.isOperator()) {
            throw new ForbiddenException("Solo el operador cambia los ajustes de la plataforma");
        }
    }
}
