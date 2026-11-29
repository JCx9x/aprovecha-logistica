package logistica.juncan.matching;

import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

/** Permite filtrar por estado con el valor de la API ({@code ?status=negotiating}). */
@Component
class MatchStatusConverter implements Converter<String, MatchStatus> {

    @Override
    public MatchStatus convert(String source) {
        return MatchStatus.fromValue(source);
    }
}
