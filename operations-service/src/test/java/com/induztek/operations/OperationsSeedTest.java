package com.induztek.operations;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

class OperationsSeedTest {
    private final VisitRepository visits = mock(VisitRepository.class);
    private final ProtocolRepository protocols = mock(ProtocolRepository.class);
    private final TestRepository tests = mock(TestRepository.class);
    private final ActaRepository actas = mock(ActaRepository.class);

    @Test
    void loadsDemoVisitsProtocolsTestsAndActsOnEmptyDatabase() throws Exception {
        when(visits.count()).thenReturn(0L);
        when(visits.save(any(VisitEntity.class))).thenAnswer(call -> call.getArgument(0));

        new OperationsSeed().seedOperations(visits, protocols, tests, actas, new ObjectMapper()).run(null);

        ArgumentCaptor<VisitEntity> savedVisits = ArgumentCaptor.forClass(VisitEntity.class);
        ArgumentCaptor<ProtocolEntity> savedProtocols = ArgumentCaptor.forClass(ProtocolEntity.class);
        ArgumentCaptor<TestEntity> savedTests = ArgumentCaptor.forClass(TestEntity.class);
        ArgumentCaptor<ActaEntity> savedActs = ArgumentCaptor.forClass(ActaEntity.class);
        // 4 visitas; la V-003 se guarda dos veces porque se cierra después de crearla.
        verify(visits, times(5)).save(savedVisits.capture());
        verify(protocols, times(6)).save(savedProtocols.capture());
        verify(tests, times(4)).save(savedTests.capture());
        verify(actas, times(3)).save(savedActs.capture());

        VisitEntity v3 = savedVisits.getAllValues().get(3);
        assertEquals("V-003", v3.getId());
        assertTrue(v3.isCerrada());
        assertEquals("[\"Carlos Técnico Terreno\",\"Pedro Morales\"]", savedVisits.getAllValues().get(0).getTecnicos());

        ProtocolEntity p1 = savedProtocols.getAllValues().get(0);
        assertEquals("FORMALIZADO", p1.getEstado());
        assertEquals("ENVIADO", p1.getSyncStatus());
        assertEquals("[]", p1.getFotosJson());

        TestEntity prueba = savedTests.getAllValues().get(2);
        assertEquals("OBSERVADO", prueba.getResultado());
        assertEquals(15.0, prueba.getVariacionHistoricaPorcentaje());

        ActaEntity acta2 = savedActs.getAllValues().get(1);
        assertEquals("Minera Escondida", acta2.getCliente());
        assertTrue(acta2.isMarcaPendienteFormalizacion());
    }

    @Test
    void doesNothingWhenThereAreAlreadyVisits() throws Exception {
        when(visits.count()).thenReturn(3L);

        new OperationsSeed().seedOperations(visits, protocols, tests, actas, new ObjectMapper()).run(null);

        verify(visits, never()).save(any());
        verify(protocols, never()).save(any());
        verify(tests, never()).save(any());
        verify(actas, never()).save(any());
    }
}
