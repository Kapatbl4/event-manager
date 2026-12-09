package vv.dev.event_manager.location;

import jakarta.persistence.EntityNotFoundException;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import vv.dev.event_manager.location.model.EventLocation;
import vv.dev.event_manager.location.model.EventLocationEntity;
import vv.dev.event_manager.location.model.dto.EventLocationFullUpdateDto;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class EventLocationServiceTest {

    @Mock
    private EventLocationRepository eventLocationRepository;

    @Mock
    private EventLocationMapper eventLocationMapper;

    @InjectMocks
    private EventLocationService eventLocationService;

    private EventLocationEntity testEntity;
    private EventLocation testDomain;

    @BeforeEach
    void setUp() {
        System.out.println("--- Setting up location test data ---");
        testEntity = new EventLocationEntity();
        testEntity.setId(1L);
        testEntity.setName("Test Location");
        testEntity.setCapacity(100);
        testEntity.setDescription("Default description");

        testDomain = new EventLocation();
        testDomain.setId(1L);
        testDomain.setName("Test Location");
        testDomain.setCapacity(100);
        testDomain.setDescription("Default description");
    }

    @AfterEach
    void tearDown() {
        System.out.println("--- Cleaning up location test data ---");
        testEntity = null;
        testDomain = null;
    }

    @Nested
    @DisplayName("Positive scenarios (Success cases)")
    class PositiveScenariosTest {

        @Test
        @DisplayName("Should return location when it exists")
        void getById_ShouldReturnLocation_WhenItExists() {
            Long locationId = 1L;

            when(eventLocationRepository.findById(locationId)).thenReturn(Optional.of(testEntity));
            when(eventLocationMapper.fromEntityToDomain(testEntity)).thenReturn(testDomain);

            EventLocation result = eventLocationService.findById(locationId);

            assertNotNull(result);
            assertEquals(locationId, result.getId());
            verify(eventLocationRepository, times(1)).findById(locationId);
        }

        @Test
        @DisplayName("Should save location successfully when name is unique")
        void saveEventLocation_Success() {
            when(eventLocationRepository.existsByName(testDomain.getName())).thenReturn(false);
            when(eventLocationMapper.fromDomainToEntity(testDomain)).thenReturn(testEntity);
            when(eventLocationRepository.save(testEntity)).thenReturn(testEntity);
            when(eventLocationMapper.fromEntityToDomain(testEntity)).thenReturn(testDomain);

            EventLocation result = eventLocationService.saveEventLocation(testDomain);

            assertNotNull(result);
            assertEquals(testDomain.getId(), result.getId());

            verify(eventLocationRepository, times(1)).existsByName(testDomain.getName());
            verify(eventLocationRepository, times(1)).save(testEntity);
        }

        @Test
        @DisplayName("Should update location successfully when capacity is not decreased")
        void fullUpdateById_Success() {
            Long locationId = 1L;

            EventLocationFullUpdateDto updateDto = new EventLocationFullUpdateDto();
            updateDto.setCapacity(150);
            updateDto.setName("Updated Name");
            updateDto.setAddress("New Address");

            when(eventLocationRepository.findById(locationId)).thenReturn(Optional.of(testEntity));
            when(eventLocationRepository.save(testEntity)).thenReturn(testEntity);
            when(eventLocationMapper.fromEntityToDomain(testEntity)).thenReturn(testDomain);

            EventLocation result = eventLocationService.fullUpdateById(locationId, updateDto);

            assertNotNull(result);
            assertEquals("Default description", result.getDescription());
            verify(eventLocationMapper, times(1)).updateEntityFromDto(testEntity, updateDto);
            verify(eventLocationRepository, times(1)).save(testEntity);
        }

        @Test
        @DisplayName("Should delete location successfully when it exists")
        void deleteById_Success() {
            Long locationId = 1L;
            when(eventLocationRepository.existsById(locationId)).thenReturn(true);

            eventLocationService.deleteById(locationId);

            verify(eventLocationRepository, times(1)).existsById(locationId);
            verify(eventLocationRepository, times(1)).deleteById(locationId);
        }

    }

    @Nested
    @DisplayName("Negative scenarios (Error cases)")
    class NegativeScenariosTest {

        @Test
        @DisplayName("Should throw EntityNotFoundException when location not found")
        void shouldThrow_EntityNotFoundException_whenLocationNotFound() {
            Long locationId = 99L;

            when(eventLocationRepository.findById(locationId)).thenReturn(Optional.empty());

            assertThrows(
                    EntityNotFoundException.class,
                    () -> eventLocationService.findById(locationId)
            );

            verify(eventLocationRepository, times(1)).findById(locationId);
            verifyNoInteractions(eventLocationMapper);
        }

        @Test
        @DisplayName("Should throw IllegalArgumentException when name is already taken")
        void saveEventLocation_ShouldThrowException_WhenNameIsTaken() {
            when(eventLocationRepository.existsByName(testDomain.getName())).thenReturn(true);

            assertThrows(
                    IllegalArgumentException.class,
                    () -> eventLocationService.saveEventLocation(testDomain)
            );

            verify(eventLocationRepository, never()).save(any(EventLocationEntity.class));
            verifyNoInteractions(eventLocationMapper);
        }

        @Test
        @DisplayName("Should throw IllegalArgumentException when capacity is decreased")
        void fullUpdateById_ShouldThrowException_WhenCapacityIsDecreased() {
            Long locationId = 1L;
            EventLocationFullUpdateDto updateDto = new EventLocationFullUpdateDto();
            updateDto.setCapacity(50);

            when(eventLocationRepository.findById(locationId)).thenReturn(Optional.of(testEntity));

            assertThrows(
                    IllegalArgumentException.class,
                    () -> eventLocationService.fullUpdateById(locationId, updateDto)
            );

            verify(eventLocationRepository, never()).save(any(EventLocationEntity.class));
            verify(eventLocationMapper, never()).updateEntityFromDto(any(), any());
        }

        @Test
        @DisplayName("Should throw EntityNotFoundException when deleting non-existent location")
        void deleteById_ShouldThrowException_WhenNotFound() {
            Long locationId = 99L;
            when(eventLocationRepository.existsById(locationId)).thenReturn(false);

            assertThrows(
                    EntityNotFoundException.class,
                    () -> eventLocationService.deleteById(locationId)
            );

            verify(eventLocationRepository, never()).deleteById(anyLong());
        }

    }
}
