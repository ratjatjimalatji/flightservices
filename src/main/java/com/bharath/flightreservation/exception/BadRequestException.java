package com.bharath.flightreservation.exception;

/** Input that passes bean validation but is still invalid. Mapped to 400. */
public class BadRequestException extends RuntimeException {

	private static final long serialVersionUID = 1L;

	public BadRequestException(String message) {
		super(message);
	}

}
