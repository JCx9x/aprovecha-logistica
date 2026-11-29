package logistica.juncan.shipments;

import org.springframework.core.convert.converter.Converter;
import org.springframework.stereotype.Component;

/** Permite filtrar por estado con el valor de la API ({@code ?status=open}). */
@Component
class ShipmentStatusConverter implements Converter<String, ShipmentStatus> {

    @Override
    public ShipmentStatus convert(String source) {
        return ShipmentStatus.fromValue(source);
    }
}
