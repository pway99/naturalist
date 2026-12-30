package com.naturalist.vertebrates;

import com.naturalist.infrastructure.DomainService;

@DomainService
class VertebrateCommandImpl implements VertebrateCommand {

    private final ImageCommand images;
    private final ObservationCommand observations;
    private final PhotoCommand photos;

    VertebrateCommandImpl(ImageCommand images, ObservationCommand observations, PhotoCommand photos) {
        this.images = images;
        this.observations = observations;
        this.photos = photos;
    }

    @Override
    public ImageCommand images() {
        return images;
    }

    @Override
    public ObservationCommand observations() {
        return observations;
    }

    @Override
    public PhotoCommand photos() {
        return photos;
    }
}
