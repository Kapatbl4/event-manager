package vv.dev.event_manager.location;

import jakarta.persistence.EntityNotFoundException;
import jakarta.validation.Valid;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import vv.dev.event_manager.location.model.EventLocation;
import vv.dev.event_manager.location.model.EventLocationEntity;
import vv.dev.event_manager.location.model.dto.EventLocationFullUpdateDto;
import vv.dev.event_manager.location.model.dto.PageDto;

import java.util.Optional;


@Service
public class EventLocationService {

    private static final Logger log = LoggerFactory.getLogger(EventLocationService.class);

    private final EventLocationRepository eventLocationRepository;
    private final EventLocationMapper eventLocationMapper;


    public EventLocationService(
            EventLocationRepository eventLocationRepository,
            EventLocationMapper eventLocationMapper
    ) {
        this.eventLocationRepository = eventLocationRepository;
        this.eventLocationMapper = eventLocationMapper;
    }

    @CacheEvict(
            value = "locations",
            allEntries = true
    )
    @Transactional
    public EventLocation saveEventLocation(EventLocation eventLocation) {
        if (eventLocationRepository.existsByName(eventLocation.getName())) {
            throw new IllegalArgumentException("Event location name is already taken");
        }

        var entityToSave = eventLocationMapper.fromDomainToEntity(eventLocation);

        return eventLocationMapper.fromEntityToDomain(eventLocationRepository.save(entityToSave));
    }

    @Cacheable(
            value = "locations",
            key = "'all_' + #pageable.pageNumber + '_' + #pageable.pageSize"
    )
    public PageDto<EventLocation> findAll(Pageable pageable) {

        log.debug("Cache miss for locations list (page: {}, size: {}). Fetching from DB.",
                pageable.getPageNumber(), pageable.getPageSize());

        Page<EventLocation> page = eventLocationRepository
                .findAll(pageable)
                .map(eventLocationMapper::fromEntityToDomain);
        return new PageDto<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }

    @Cacheable(
            value = "location",
            key = "#locationId"
    )
    public EventLocation findById(Long locationId) {

        log.debug("Cache miss for location with id: {}. Fetching from DB.", locationId);

        Optional<EventLocationEntity> entity = eventLocationRepository.findById(locationId);
        if (entity.isEmpty()) {
            throw new EntityNotFoundException("Entity not found");
        }

        return eventLocationMapper.fromEntityToDomain(entity.get());
    }

    @Caching(evict = {
            @CacheEvict(value = "location", key = "#locationId"),
            @CacheEvict(value = "locations", allEntries = true)
    })
    @Transactional
    public void deleteById(Long locationId) {

        log.info("Attempting to delete location with id: {}", locationId);

        if (!eventLocationRepository.existsById(locationId)) {
            throw new EntityNotFoundException("Entity not found");
        }
        eventLocationRepository.deleteById(locationId);
    }

    @Caching(evict = {
            @CacheEvict(value = "location", key = "#locationId"),
            @CacheEvict(value = "locations", allEntries = true)
    })
    @Transactional
    public EventLocation fullUpdateById(
            Long locationId,
            @Valid EventLocationFullUpdateDto eventLocationFullUpdateDto
    ) {

        log.info("Attempting to update location with id: {}", locationId);

        Optional<EventLocationEntity> foundEntity = eventLocationRepository.findById(locationId);
        if (foundEntity.isEmpty()) {
            throw new EntityNotFoundException("Entity not found");
        }

        EventLocationEntity entity = foundEntity.get();

        if(eventLocationFullUpdateDto.getCapacity() < entity.getCapacity()) {
            throw new IllegalArgumentException("Capacity cannot be changed to low");
        }

        eventLocationMapper.updateEntityFromDto(entity, eventLocationFullUpdateDto);

        return eventLocationMapper.fromEntityToDomain(eventLocationRepository.save(entity));
    }

}
