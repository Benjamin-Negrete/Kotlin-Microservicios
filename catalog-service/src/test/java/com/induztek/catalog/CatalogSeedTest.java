package com.induztek.catalog;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class CatalogSeedTest {
    @Test
    void loadsDemoEquipmentAndInstrumentsOnEmptyDatabase() throws Exception {
        EquipoRepository equipos = mock(EquipoRepository.class);
        InstrumentoRepository instrumentos = mock(InstrumentoRepository.class);
        when(equipos.findByCodigo(any())).thenReturn(Optional.empty());
        when(instrumentos.existsById(any())).thenReturn(false);

        new CatalogSeed().seedCatalog(equipos, instrumentos).run(null);

        ArgumentCaptor<EquipoEntity> equiposGuardados = ArgumentCaptor.forClass(EquipoEntity.class);
        ArgumentCaptor<InstrumentoEntity> instrumentosGuardados = ArgumentCaptor.forClass(InstrumentoEntity.class);
        verify(equipos, times(11)).save(equiposGuardados.capture());
        verify(instrumentos, times(5)).save(instrumentosGuardados.capture());
        assertEquals("TR-500KVA-01", equiposGuardados.getAllValues().get(0).getCodigo());
        assertTrue(instrumentosGuardados.getAllValues().stream().allMatch(InstrumentoEntity::isActivo));
    }

    @Test
    void doesNotDuplicateDataThatAlreadyExists() throws Exception {
        EquipoRepository equipos = mock(EquipoRepository.class);
        InstrumentoRepository instrumentos = mock(InstrumentoRepository.class);
        when(equipos.findByCodigo(any())).thenReturn(Optional.of(mock(EquipoEntity.class)));
        when(instrumentos.existsById(any())).thenReturn(true);

        new CatalogSeed().seedCatalog(equipos, instrumentos).run(null);

        verify(equipos, never()).save(any());
        verify(instrumentos, never()).save(any());
    }
}
