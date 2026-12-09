package vv.dev.event_manager.events;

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
import vv.dev.event_manager.events.model.Event;
import vv.dev.event_manager.events.model.EventEntity;
import vv.dev.event_manager.events.model.dto.EventUpdateDto;
import vv.dev.event_manager.events.utils.EventMapper;
import vv.dev.event_manager.events.utils.PermissionService;
import vv.dev.event_manager.kafka.EventChangeCollector;
import vv.dev.event_manager.kafka.EventMessageBuilder;
import vv.dev.event_manager.kafka.outbox.OutboxService;
import vv.dev.event_manager.location.EventLocationMapper;
import vv.dev.event_manager.location.EventLocationRepository;
import vv.dev.event_manager.location.model.EventLocation;
import vv.dev.event_manager.location.model.EventLocationEntity;
import vv.dev.event_manager.registration.RegistrationService;
import vv.dev.event_manager.user.UserMapper;
import vv.dev.event_manager.user.UserRepository;
import vv.dev.event_manager.user.model.User;
import vv.dev.event_manager.user.model.UserEntity;
import vv.dev.eventcommon.kafka.ChangeItem;
import vv.dev.eventcommon.kafka.EventChangeKafkaMessage;

import java.nio.file.AccessDeniedException;
import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class EventServiceTest {

    @Mock
    private EventRepository eventRepository;
    @Mock
    private EventLocationRepository eventLocationRepository;
    @Mock
    private UserRepository userRepository;
    @Mock
    private EventMapper eventMapper;
    @Mock
    private EventLocationMapper eventLocationMapper;
    @Mock
    private UserMapper userMapper;
    @Mock
    private PermissionService permissionService;
    @Mock
    private RegistrationService registrationService;
    @Mock
    private OutboxService outboxService;
    @Mock
    private EventMessageBuilder eventMessageBuilder;
    @Mock
    private EventChangeCollector eventChangeCollector;

    @InjectMocks
    private EventService eventService;

    private EventEntity testEventEntity;
    private Event testEvent;

    @BeforeEach
    void setUp() {
        System.out.println("--- Setting up test data ---");
        testEventEntity = new EventEntity();
        testEventEntity.setId(1L);

        testEvent = new Event();
        testEvent.setId(1L);
    }

    @AfterEach
    void tearDown() {
        System.out.println("--- Cleaning up after test ---");
        testEventEntity = null;
        testEvent = null;
    }

    @Nested
    @DisplayName("Positive scenarios (Success cases)")
    class PositiveScenariosTest {

        @Test
        @DisplayName("Should return event when event exists")
        void getEventByIdWhenExists() {
            Long eventId = 1L;
            when(eventRepository.findById(eventId)).thenReturn(Optional.of(testEventEntity));
            when(eventMapper.fromEntityToDomain(testEventEntity)).thenReturn(testEvent);

            Event result = eventService.getEventById(eventId);

            assertNotNull(result);
            assertEquals(eventId, result.getId());
            verify(eventRepository, times(1)).findById(eventId);
        }

        @Test
        @DisplayName("Should create event successfully")
        void createEventSuccess() {
            testEvent = createEventWithLocation();

            when(eventRepository.findEventsByLocationAndInTheFutureOrPresent(anyLong()))
                    .thenReturn(Collections.emptyList());

            when(eventMapper.fromDomainToEntity(testEvent)).thenReturn(testEventEntity);
            when(eventRepository.save(testEventEntity)).thenReturn(testEventEntity);
            when(eventMapper.fromEntityToDomain(testEventEntity)).thenReturn(testEvent);

            Event createdEvent = eventService.createEvent(testEvent);

            assertNotNull(createdEvent);
            assertEquals(testEvent.getId(), createdEvent.getId());
            verify(eventRepository, times(1)).save(any(EventEntity.class));
        }

        @Test
        @DisplayName("Should update event successfully when user has permission")
        void updateEventSuccess() throws AccessDeniedException {
            Long eventId = 1L;
            Long userId = 10L;

            EventUpdateDto updateDto = new EventUpdateDto();
            updateDto.setName("Updated Name");

            User user = new User();
            user.setId(userId);

            EventEntity entityInDb = createEventEntityWithLocation();
            entityInDb.setId(eventId);
            entityInDb.setName("Old Name");

            Event oldEvent = createEventWithLocation();
            oldEvent.setId(eventId);
            oldEvent.setName("Old name");
            oldEvent.setStatus(EventStatus.WAIT_START);

            Event newEvent = createEventWithLocation();
            newEvent.setId(eventId);
            newEvent.setName("New Name");
            newEvent.setStatus(EventStatus.WAIT_START);

            when(eventRepository.findById(eventId)).thenReturn(Optional.of(entityInDb));

            when(eventMapper.fromEntityToDomain(entityInDb))
                    .thenReturn(oldEvent)
                    .thenReturn(newEvent);

            UserEntity userEntity = new UserEntity();
            userEntity.setId(userId);
            when(userRepository.findById(userId)).thenReturn(Optional.of(userEntity));
            when(userMapper.fromEntityToDomain(userEntity)).thenReturn(user);

            when(permissionService.isAdminOrOwner(user, newEvent)).thenReturn(true);

            when(eventRepository.findEventsByLocationAndInTheFutureOrPresent(anyLong()))
                    .thenReturn(Collections.emptyList());

            EventEntity updatedEntity = createEventEntityWithLocation();
            updatedEntity.setId(eventId);
            when(eventMapper.fromDomainToEntity(any(Event.class))).thenReturn(updatedEntity);
            when(eventRepository.save(updatedEntity)).thenReturn(updatedEntity);
            when(eventMapper.fromEntityToDomain(updatedEntity)).thenReturn(newEvent);

            List<ChangeItem> changes = List.of(new ChangeItem("name", "Old Name", "New Name"));
            when(eventChangeCollector.collectEventChanges(oldEvent, newEvent)).thenReturn(changes);

            Event result = eventService.updateEvent(eventId, updateDto, userId);

            assertNotNull(result);
            assertEquals(eventId, result.getId());

            verify(eventRepository, times(1)).save(any(EventEntity.class));

            verify(eventChangeCollector, times(1)).collectEventChanges(oldEvent, newEvent);

            verify(outboxService, times(1)).saveMessage(any());
        }

        @Test
        @DisplayName("Should cancel event successfully when user has permission and status is WAIT_START")
        void deleteEvent_Success() throws AccessDeniedException {
            Long eventId = 1L;
            Long userId = 10L;

            User user = new User();
            user.setId(userId);

            UserEntity userEntity = new UserEntity();
            userEntity.setId(userId);

            Event testEvent = createEventWithLocation();
            testEvent.setId(eventId);
            testEvent.setStatus(EventStatus.WAIT_START);

            EventEntity entityInDb = createEventEntityWithLocation();
            entityInDb.setId(eventId);

            when(eventRepository.findById(eventId)).thenReturn(Optional.of(entityInDb));
            when(eventMapper.fromEntityToDomain(entityInDb)).thenReturn(testEvent);

            when(userRepository.findById(userId)).thenReturn(Optional.of(userEntity));
            when(userMapper.fromEntityToDomain(userEntity)).thenReturn(user);

            when(permissionService.isAdminOrOwner(user, testEvent)).thenReturn(true);

            when(registrationService.findAllEventParticipants(eventId)).thenReturn(Collections.emptyList());

            when(eventMapper.fromDomainToEntity(any(Event.class))).thenReturn(entityInDb);

            EventChangeKafkaMessage mockKafkaMessage = mock(EventChangeKafkaMessage.class);
            when(eventMessageBuilder.createStatusChangedMessage(any(Event.class), any(), any(), anyString(), anyString()))
                    .thenReturn(mockKafkaMessage);

            eventService.deleteEvent(eventId, userId);

            assertEquals(EventStatus.CANCELLED, testEvent.getStatus());

            verify(eventRepository, times(1)).save(any(EventEntity.class));

            verify(registrationService, times(1)).cancelRegistrationsOnCancelledEvent(eventId);

            verify(outboxService, times(1)).saveMessage(mockKafkaMessage);
        }

    }

    @Nested
    @DisplayName("Negative scenarios (Error cases)")
    class NegativeScenariosTest {

        @Test
        @DisplayName("Should throw EntityNotFoundException when event not found")
        void getEventByIdWhenNotExists() {
            Long eventId = 99L;
            when(eventRepository.findById(eventId)).thenReturn(Optional.empty());

            EntityNotFoundException exception = assertThrows(
                    EntityNotFoundException.class,
                    () -> eventService.getEventById(eventId)
            );

            verify(eventRepository, times(1)).findById(eventId);
            verifyNoInteractions(eventMapper);
        }

        @Test
        @DisplayName("Should throw exception when max places exceed location capacity")
        void createEvent_ShouldThrowException_WhenMaxPlacesExceedCapacity() {
            testEvent = createEventWithLocation();
            testEvent.setMaxPlaces(500);

            when(eventRepository.findEventsByLocationAndInTheFutureOrPresent(anyLong()))
                    .thenReturn(Collections.emptyList());

            assertThrows(
                    IllegalArgumentException.class,
                    () -> eventService.createEvent(testEvent)
            );

            verify(eventRepository, never()).save(any(EventEntity.class));
        }

        @Test
        @DisplayName("Should throw exception when time conflict")
        void createEvent_ShouldThrowException_WhenTimeConflict() {
            testEvent = createEventWithLocation();
            testEvent.setMaxPlaces(50);

            EventEntity conflictingEvent = createEventEntityWithLocation();
            conflictingEvent.setId(2L);
            conflictingEvent.setDate(testEvent.getDate().minusMinutes(30));
            conflictingEvent.setDuration(120);
            conflictingEvent.setStatus(EventStatus.WAIT_START.name());

            when(eventRepository.findEventsByLocationAndInTheFutureOrPresent(anyLong()))
                    .thenReturn(List.of(conflictingEvent));

            assertThrows(
                    IllegalArgumentException.class,
                    () -> eventService.createEvent(testEvent)
            );

            verify(eventRepository, never()).save(any(EventEntity.class));
        }

        @Test
        @DisplayName("Should throw AccessDeniedException when user has no permission")
        void updateEvent_ShouldThrowException_WhenUserHasNoPermission() {
            Long eventId = 1L;
            Long userId = 10L;
            EventUpdateDto updateDto = new EventUpdateDto();

            User user = new User();
            user.setId(userId);

            EventEntity entityInDb = createEventEntityWithLocation();
            entityInDb.setId(eventId);

            Event testEvent = createEventWithLocation();
            testEvent.setId(eventId);
            testEvent.setStatus(EventStatus.WAIT_START);

            when(eventRepository.findById(eventId)).thenReturn(Optional.of(entityInDb));
            when(eventMapper.fromEntityToDomain(entityInDb)).thenReturn(testEvent);

            UserEntity userEntity = new UserEntity();
            userEntity.setId(userId);
            when(userRepository.findById(userId)).thenReturn(Optional.of(userEntity));
            when(userMapper.fromEntityToDomain(userEntity)).thenReturn(user);

            when(permissionService.isAdminOrOwner(user, testEvent)).thenReturn(false);

            assertThrows(
                    AccessDeniedException.class,
                    () -> eventService.updateEvent(eventId, updateDto, userId)
            );

            verify(eventRepository, never()).save(any(EventEntity.class));
            verifyNoInteractions(eventChangeCollector);
            verifyNoInteractions(outboxService);
        }

        @Test
        @DisplayName("Should throw IllegalStateException when trying to cancel a STARTED event")
        void deleteEvent_ShouldThrowException_WhenStatusIsNotWaitStart() throws AccessDeniedException {
            Long eventId = 1L;
            Long userId = 10L;

            User user = new User();
            user.setId(userId);

            UserEntity userEntity = new UserEntity();
            userEntity.setId(userId);

            Event testEvent = createEventWithLocation();
            testEvent.setId(eventId);
            testEvent.setStatus(EventStatus.STARTED);

            EventEntity entityInDb = createEventEntityWithLocation();
            entityInDb.setId(eventId);

            when(eventRepository.findById(eventId)).thenReturn(Optional.of(entityInDb));
            when(eventMapper.fromEntityToDomain(entityInDb)).thenReturn(testEvent);

            when(userRepository.findById(userId)).thenReturn(Optional.of(userEntity));
            when(userMapper.fromEntityToDomain(userEntity)).thenReturn(user);

            when(permissionService.isAdminOrOwner(user, testEvent)).thenReturn(true);

            assertThrows(
                    IllegalStateException.class,
                    () -> eventService.deleteEvent(eventId, userId)
            );

            verify(eventRepository, never()).save(any(EventEntity.class));
            verify(registrationService, never()).cancelRegistrationsOnCancelledEvent(anyLong());
            verifyNoInteractions(outboxService);
        }

        @Test
        @DisplayName("Should throw EntityNotFoundException when updating non-existent event")
        void updateEvent_ShouldThrowException_WhenEventNotFound() {
            Long eventId = 99L;
            Long userId = 10L;
            EventUpdateDto updateDto = new EventUpdateDto();

            when(eventRepository.findById(eventId)).thenReturn(Optional.empty());

            assertThrows(
                    EntityNotFoundException.class,
                    () -> eventService.updateEvent(eventId, updateDto, userId)
            );

            verify(eventRepository, never()).save(any(EventEntity.class));
            verifyNoInteractions(userRepository);
            verifyNoInteractions(permissionService);
        }

        @Test
        @DisplayName("Should throw AccessDeniedException when deleting event without permission")
        void deleteEvent_ShouldThrowException_WhenUserHasNoPermission() throws AccessDeniedException {
            Long eventId = 1L;
            Long userId = 10L;

            User user = new User();
            user.setId(userId);

            EventEntity entityInDb = createEventEntityWithLocation();
            entityInDb.setId(eventId);

            Event testEvent = createEventWithLocation();
            testEvent.setId(eventId);
            testEvent.setStatus(EventStatus.WAIT_START);

            when(eventRepository.findById(eventId)).thenReturn(Optional.of(entityInDb));
            when(eventMapper.fromEntityToDomain(entityInDb)).thenReturn(testEvent);

            UserEntity userEntity = new UserEntity();
            userEntity.setId(userId);
            when(userRepository.findById(userId)).thenReturn(Optional.of(userEntity));
            when(userMapper.fromEntityToDomain(userEntity)).thenReturn(user);

            when(permissionService.isAdminOrOwner(user, testEvent)).thenReturn(false);

            assertThrows(
                    AccessDeniedException.class,
                    () -> eventService.deleteEvent(eventId, userId)
            );

            verify(eventRepository, never()).save(any(EventEntity.class));
            verify(registrationService, never()).cancelRegistrationsOnCancelledEvent(anyLong());
            verifyNoInteractions(outboxService);
        }

        @Test
        @DisplayName("Should throw IllegalArgumentException when max places less than occupied places")
        void updateEvent_ShouldThrowException_WhenMaxPlacesLessThanOccupied() throws AccessDeniedException {
            Long eventId = 1L;
            Long userId = 10L;

            EventUpdateDto updateDto = new EventUpdateDto();
            updateDto.setMaxPlaces(10);

            User user = new User();
            user.setId(userId);

            UserEntity userEntity = new UserEntity();
            userEntity.setId(userId);

            Event oldEvent = createEventWithLocation();
            oldEvent.setStatus(EventStatus.WAIT_START);
            oldEvent.setOccupiedPlaces(50);
            oldEvent.setMaxPlaces(200);

            EventEntity entityInDb = createEventEntityWithLocation();

            when(eventRepository.findById(eventId)).thenReturn(Optional.of(entityInDb));
            when(eventMapper.fromEntityToDomain(entityInDb)).thenReturn(oldEvent);

            when(userRepository.findById(userId)).thenReturn(Optional.of(userEntity));
            when(userMapper.fromEntityToDomain(userEntity)).thenReturn(user);
            when(permissionService.isAdminOrOwner(user, oldEvent)).thenReturn(true);

            assertThrows(
                    IllegalArgumentException.class,
                    () -> eventService.updateEvent(eventId, updateDto, userId)
            );

            verify(eventRepository, never()).save(any(EventEntity.class));
            verifyNoInteractions(eventChangeCollector);
            verifyNoInteractions(outboxService);
        }
    }

    private Event createEventWithLocation() {
        EventLocation location = new EventLocation();
        location.setId(1L);
        location.setCapacity(100);
        Event event = new Event();
        event.setLocation(location);
        event.setMaxPlaces(50);
        event.setDate(LocalDateTime.now().plusDays(1));
        event.setDuration(60);
        return event;
    }

    private EventEntity createEventEntityWithLocation() {
        EventLocationEntity locationEntity = new EventLocationEntity();
        locationEntity.setId(1L);
        locationEntity.setCapacity(100);
        EventEntity event = new EventEntity();
        event.setLocation(locationEntity);
        event.setMaxPlaces(50);
        event.setDate(LocalDateTime.now().plusDays(1));
        event.setDuration(60);
        event.setStatus(EventStatus.WAIT_START.name());
        return event;
    }
}
