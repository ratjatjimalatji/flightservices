package com.bharath.flightreservation.entities;

import com.fasterxml.jackson.annotation.JsonIgnore;

import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

@Entity
public class Passenger extends AbstractEntity {

	@NotBlank
	@Size(max = 256)
	private String firstName;

	@NotBlank
	@Size(max = 256)
	private String lastName;

	@Size(max = 256)
	private String middleName;

	@Email(regexp = "^[A-Za-z0-9_%+-]+(?:\\.[A-Za-z0-9_%+-]+)*@(?:[A-Za-z0-9](?:[A-Za-z0-9-]{0,61}[A-Za-z0-9])?\\.)+[A-Za-z]{2,63}$" , message = "Invalid email address")
	@Size(max = 50)
	private String email;

	@Size(max = 10)
	private String phone;

	/**
	 * The account that booked this passenger, used for ownership checks. Null for
	 * passengers created by staff or loaded from the sample data.
	 *
	 * @JsonIgnore works in both directions, and both matter:
	 * - out: Jackson would otherwise serialize the whole AppUser, password hash included;
	 * - in:  a client could otherwise send {"user": {"id": 5}} and attach a passenger
	 *        to someone else's account (mass assignment).
	 */
	@JsonIgnore
	@ManyToOne(fetch = FetchType.LAZY)
	@JoinColumn(name = "user_id")
	private AppUser user;

	public String getFirstName() {
		return firstName;
	}

	public void setFirstName(String firstName) {
		this.firstName = firstName;
	}

	public String getLastName() {
		return lastName;
	}

	public void setLastName(String lastName) {
		this.lastName = lastName;
	}

	public String getMiddleName() {
		return middleName;
	}

	public void setMiddleName(String middleName) {
		this.middleName = middleName;
	}

	public String getEmail() {
		return email;
	}

	public void setEmail(String email) {
		this.email = email;
	}

	public AppUser getUser() {
		return user;
	}

	public void setUser(AppUser user) {
		this.user = user;
	}

	public String getPhone() {
		return phone;
	}

	public void setPhone(String phone) {
		this.phone = phone;
	}

	@Override
	public String toString() {
		return "Passenger [id=" + getId() + ", firstName=" + firstName + ", lastName=" + lastName + "]";
	}

}
