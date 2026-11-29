package logistica.juncan.trips;

import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

/** Permite filtrar por estado con el valor de la API ({@code ?status=published}). */
@Component
class TripStatusConverter implements Converter<String, TripStatus> {

    @Override
    public TripStatus convert(String source) {
        return TripStatus.fromValue(source);
    }
}
