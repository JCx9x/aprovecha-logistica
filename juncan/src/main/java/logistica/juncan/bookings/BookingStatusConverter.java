package logistica.juncan.bookings;

import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

/** Permite filtrar por estado con el valor de la API ({@code ?status=confirmed}). */
@Component
class BookingStatusConverter implements Converter<String, BookingStatus> {

    @Override
    public BookingStatus convert(String source) {
        return BookingStatus.fromValue(source);
    }
}
