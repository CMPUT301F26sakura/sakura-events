/**
 * File: FirestoreDriver.kt
 * Purpose: Manages Firebase Firestore persistence, real-time snapshot listeners,
 * device-based anonymous authentication, and object serialization/deserialization
 * for campsites, entrants, owners, admins, reservations, lotteries, notifications, and images.
 *
 * User Stories Addressed:
 * - US 01.01.03, US 01.01.04, US 01.01.05, US 01.01.06: Load and query campsites and details.
 * - US 01.02.01, US 01.02.02: Persist joining and leaving campsite lottery waiting lists.
 * - US 01.03.01, US 01.03.02: Persist lottery win and loss notifications.
 * - US 01.09.01: Identify entrant by device via Firebase Anonymous Authentication / device ID.
 * - US 02.01.01, US 02.01.02, US 02.01.03, US 02.01.04, US 02.02.01, US 02.03.01: Create, view, and update campsites.
 * - US 02.04.01, US 02.04.02, US 02.04.03, US 02.04.04, US 02.04.05, US 02.04.06, US 02.04.07, US 02.05.01: Manage lottery listings and draw winners.
 * - US 03.01.01, US 03.02.01, US 03.03.01, US 03.04.01, US 03.05.01, US 03.11.01: Admin browsing and removal operations.
 */

package com.example.sakuraevents

import com.google.android.gms.tasks.Task
import com.google.android.gms.tasks.Tasks
import kotlin.to
import com.google.firebase.Firebase
import com.google.firebase.firestore.firestore
import com.google.firebase.auth.FirebaseAuth
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.snapshots.SnapshotStateMap
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.ImageBitmap


/**
 * This class handles the process of converting the various classes to and from their firestore
 * forms.
 */
class FirestoreDriver {

    // Automatically update the UI when reservations change.
    private val _reservations = mutableStateMapOf<String, Reservation>()
    // The following _campsites and _owners lines were written with help from Anthropic, Claude (Claude Code), "Add owner campsite support", 2026-11-05
    // mutableStateMapOf lets Compose screens redraw automatically when these maps change.
    private val _campsites = mutableStateMapOf<String, Campsite>()
    private val _entrants = mutableStateMapOf<String, Entrant>()
    private val _owners = mutableStateMapOf<String, CampsiteOwner>()
    private val _admins = mutableStateMapOf<String, Admin>()
    // The notifications lines below were written with help from Anthropic, Claude, "Save and load notifications in Firestore", 2026-11-25
    private val _notifications = mutableStateMapOf<String, Notification>()
    // Raw notification documents, kept so notifications can be rebuilt once users and campsites have loaded.
    private val _notification_docs = mutableMapOf<String, Map<String, Any>>()
    // Name: Arham Ahmed
    // The lottery lines below were written with help from Anthropic, Claude (Claude Code), "Save and load owner lottery listings in Firestore", 2026-11-26
    // Lotteries (US 02.04.01, 02.04.02, 02.04.03, 02.04.06). Lottery has no owner field, so the owner of each
    // lottery is kept in _lottery_owner_uids, the same way _user_owned_campsite_uids works for campsites.
    private val _lotteries = mutableStateMapOf<String, Lottery>()
    private val _lottery_owner_uids = mutableStateMapOf<String, String>()
    // Raw lottery documents, kept so lotteries can be rebuilt once their campsites have loaded.
    private val _lottery_docs = mutableMapOf<String, Map<String, Any>>()
    // Track raw campsite waitlist UIDs and load flags so auto-draw waits until users and campsites finish loading.
    private val _campsite_waitlist_uids = mutableMapOf<String, List<String>>()
    private var _users_loaded = false
    private var _campsites_loaded = false
    private val _auto_draw_in_flight = mutableSetOf<String>()

    val reservations: Map<String, Reservation> get() = _reservations
    val campsites: Map<String, Campsite> get() = _campsites
    val entrants: Map<String, Entrant> get() = _entrants
    val owners: Map<String, CampsiteOwner> get() = _owners
    val admins: Map<String, Admin> get() = _admins
    val notifications: Map<String, Notification> get() = _notifications
    val lotteries: Map<String, Lottery> get() = _lotteries

    val db = Firebase.firestore
    // private val auth = FirebaseAuth.getInstance().signInAnonymously()
    private val reservations_ref = db.collection("reservations")
    private val campsites_ref = db.collection("campsites")
    private val entrants_ref = db.collection("entrants")
    private val owners_ref = db.collection("owners")
    private val admins_ref = db.collection("admins")
    private val notifications_ref = db.collection("notifications")
    private val lotteries_ref = db.collection("lotteries")
    // Store lottery offers and update the screen when they change.
    private val _lotteryOffers = mutableStateMapOf<String, Map<String, Any>>()
    val lotteryOffers: Map<String, Map<String, Any>> get() = _lotteryOffers
    // Stores offers for entrants who win a lottery.
    private val lottery_offers_ref = db.collection("lottery_offers")

    // Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Optional campsite image stored as Base64 in Firestore for US 02.01.02", 2026-11-28
    // Campsite photos (US 02.01.02), one Base64 JPEG per document. They are fetched only when a screen
    // needs one (see loadImage) instead of with a snapshot listener, so the app does not download every photo.
    private val images_ref = db.collection("images")
    private val _images = mutableStateMapOf<String, ImageBitmap>()
    // Image IDs already being fetched or fetched, so each photo is only requested once.
    private val _image_requests = mutableSetOf<String>()
    /** Campsite photos loaded so far, by image document ID. Screens redraw when a photo arrives. */
    val images: Map<String, ImageBitmap> get() = _images

    // Name: Devesh Darji
    // The following function / lines of code were generated / modified by Google Gemini Neon Model.
    // Prompt: "How do I store the logged-in user and owned campsites as Compose state in FirestoreDriver so the UI updates live when roles change?" 2026-11-22
    // Added Compose-observable maps/state (_all_users, _user_owned_campsite_uids, current_user_uid, current_user, users_ref) and getOwnedCampsites().
    private val _all_users = mutableStateMapOf<String, Admin>()
    private val _user_owned_campsite_uids = mutableStateMapOf<String, List<String>>()

    val all_users: Map<String, Admin> get() = _all_users
    fun getOwnedCampsites(uid: String?): List<Campsite> {
        if (uid == null) return emptyList()
        return _user_owned_campsite_uids[uid]?.mapNotNull { _campsites[it] } ?: emptyList()
    }

    var current_user_uid by mutableStateOf<String?>(null)
        private set
    var current_user by mutableStateOf<Admin?>(null)
        private set

    private val users_ref = db.collection("users")


    /**
     *
     */
    init {
        // Load lottery offers from Firebase.
        lottery_offers_ref.addSnapshotListener {snapshot, error ->
            if (error != null){
                return@addSnapshotListener
            }
            // Update the list with the latest offers.
            _lotteryOffers.clear()
            snapshot?.documents?.forEach{document ->
                val data = document.data ?: return@forEach
                _lotteryOffers[document.id] = data
            }
        }
        //Tasks.await(auth.signInAnonymously())


        // Each of these ref.addSnapshotListener are what handle both assembling the arrays and updating them.
        // This code is adapted from the lab05 listyCity code. It is mostly modified in how it retrieves
        // the info from the document file because parts of our classes don't serialize cleanly.
        //assert(false)

        // Name: Devesh Darji
        // The following function / lines of code were generated / modified by Google Gemini Neon Model.
        // Prompt: "How do I use Firebase Anonymous Auth with a single users collection and boolean role flags, and prevent snapshot listener crashes?" 2026-11-22
        // Implemented anonymous sign-in with automatic default entrant creation, a unified users_ref listener populating role maps via has_*_access, and null-safe lookups in campsites_ref and reservations_ref.
        FirebaseAuth.getInstance().signInAnonymously().addOnSuccessListener { result ->
            val uid = result.user?.uid ?: return@addOnSuccessListener
            current_user_uid = uid
            current_user = _all_users[uid]

            val user_doc = users_ref.document(uid)
            user_doc.get().addOnSuccessListener { doc ->
                if (!doc.exists()) {
                    user_doc.set(mapOf(
                        "name" to "New User",
                        "email" to "",
                        "phone_number" to "",
                        "role" to Role.ENTRANT.name,
                        "owned_campsites" to emptyList<String>(),
                        "notifications" to emptyList<String>(),
                        "notifications_enabled" to true
                    ))
                }
            }
        }

        users_ref.addSnapshotListener { snapshot, error ->
            if (error != null) return@addSnapshotListener
            _all_users.clear()
            _entrants.clear()
            _owners.clear()
            _admins.clear()
            _user_owned_campsite_uids.clear()

            snapshot?.documents?.forEach { document ->
                val data = document.data ?: return@forEach
                val role_string = data["role"] as? String ?: Role.ENTRANT.name
                val parsed_role = try {
                    Role.valueOf(role_string.uppercase())
                } catch (e: IllegalArgumentException) {
                    Role.ENTRANT
                }
                val owned_uids = (data["owned_campsites"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                _user_owned_campsite_uids[document.id] = owned_uids

                val user = Admin(
                    UID = document.id,
                    role = parsed_role,
                    name = data["name"] as? String ?: "",
                    email = data["email"] as? String ?: "",
                    phone_number = data["phone_number"] as? String ?: "",
                    _owned_campsites = owned_uids.mapNotNull { _campsites[it] }.toMutableList()
                )

                user.setNotificationsEnabled(data["notifications_enabled"] as? Boolean ?: true)

                _all_users[document.id] = user
                if (user.has_entrant_access) _entrants[document.id] = user
                if (user.has_owner_access) _owners[document.id] = user
                if (user.has_admin_access) _admins[document.id] = user
            }

            current_user = current_user_uid?.let { _all_users[it] }
            rebuildNotifications()
            _users_loaded = true
            // Refresh campsite waitlists with the newly loaded user objects.
            _campsites.forEach { (site_uid, site) ->
                val uids = _campsite_waitlist_uids[site_uid] ?: return@forEach
                site.waiting_list.toList().forEach { site.removeFromWaitingList(it) }
                uids.mapNotNull { _all_users[it] }.forEach { site.addToWaitingList(it) }
            }
            checkAndAutoDrawLotteries()
        }

        campsites_ref.addSnapshotListener { snapshot, error ->
            if (error != null) {
                return@addSnapshotListener
            }
            _campsites.clear()
            _campsite_waitlist_uids.clear()
            snapshot?.documents?.forEach() { document ->
                val campsite: Map<String, Any>? = document.data
                if (campsite != null) {
                    val waitlist_uids = (campsite["waiting_list"] as? List<*>)?.mapNotNull { it as? String } ?: emptyList()
                    _campsite_waitlist_uids[document.id] = waitlist_uids
                    val ratings: MutableList<Pair<Entrant, Float>>
                    // I would prefer to do every property inline, but this one was too complex.
                    if ((campsite["ratings"] as List<*>).isEmpty()) {
                        ratings = mutableListOf<Pair<Entrant, Float>>()
                    }
                    else {
                        ratings = (campsite["ratings"] as List<*>).mapNotNull { map ->
                            val ratingMap = map as Map<*, *>
                            val entrantUID = ratingMap["UID"] as? String
                                ?: return@mapNotNull null
                            val entrant = _entrants[entrantUID]
                                ?: return@mapNotNull null
                            val score = ratingMap["score"] as? Number
                                ?: return@mapNotNull null

                            entrant to score.toFloat()
                        }.toMutableList()
                    }
                    val reviews = mutableMapOf<String, String>()

                    (campsite["ratings"] as? List<*>)?.forEach { item ->
                        val ratingMap = item as? Map<*, *>
                        val uid = ratingMap?.get("UID") as? String
                        val review = ratingMap?.get("review") as? String

                        if (uid != null && !review.isNullOrBlank()) {
                            reviews[uid] = review
                        }
                    }
                    _campsites[document.id] = Campsite(
                        UID = document.id,
                        name = campsite["name"] as String,
                        location = campsite["location"] as String,
                        description = campsite["description"] as String,
                        max_occupancy = (campsite["max_occupancy"] as Long).toInt(),
                        qr_code = campsite["qr_code"] as String,
                        price = (campsite["price"] as Double).toFloat(),
                        _tags = ((campsite["tags"] as List<*>).map { it as String }).toMutableList(),
                        _booking_period_dates = ((campsite["booking_period_dates"] as List<*>).map { it as String }).toMutableList(),
                        _reservations = mutableListOf<Reservation>(),
                        // The above is created without values because the reservations themselves handle adding themselves to this list.
                        _ratings = ratings,
                        _reviews = reviews,
                        average_rating = (campsite["average_rating"] as String).toFloat(),
                        _waiting_list = (campsite["waiting_list"] as List<*>).mapNotNull { (it as? String)?.let { uid -> _all_users[uid] } }.toMutableList(),
                        waitlist_capacity = (campsite["waitlist_capacity"] as Long).toInt(),
                        // Older campsites have no image_id field, so treat a missing one as "no photo" (US 02.01.02).
                        image_id = campsite["image_id"] as? String ?: "",
                        latitude = (campsite["latitude"] as? Number)?.toDouble(),
                        longitude = (campsite["longitude"] as? Number)?.toDouble()
                    )
                    _all_users.forEach { (uid, user) ->
                        _user_owned_campsite_uids[uid]?.mapNotNull { _campsites[it] }?.forEach { user.addCampsite(it) }
                    }
                }
            }
            rebuildNotifications()
            rebuildLotteries()
            _campsites_loaded = true
            checkAndAutoDrawLotteries()
        }

        // Name: Arham Ahmed
        // Written with help from Anthropic, Claude (Claude Code), "Save and load owner lottery listings in Firestore", 2026-11-26
        // Loads lotteries (US 02.04.01, US 02.04.02, US 02.04.03, US 02.04.06).
        lotteries_ref.addSnapshotListener { snapshot, error ->
            if (error != null) {
                return@addSnapshotListener
            }
            _lottery_docs.clear()
            snapshot?.documents?.forEach { document ->
                val data = document.data ?: return@forEach
                _lottery_docs[document.id] = data
            }
            rebuildLotteries()
        }

        // Loads notifications (US 01.03.01, US 01.03.02, US 02.10.01, US 02.10.02).
        notifications_ref.addSnapshotListener { snapshot, error ->
            if (error != null) {
                return@addSnapshotListener
            }
            _notification_docs.clear()
            snapshot?.documents?.forEach { document ->
                val data = document.data ?: return@forEach
                _notification_docs[document.id] = data
            }
            rebuildNotifications()
        }

        reservations_ref.addSnapshotListener { snapshot, error ->
            if (error != null) {
                return@addSnapshotListener
            }
            _reservations.clear()
            snapshot?.documents?.forEach() { document ->
                val reservation: Map<String, Any>? = document.data
                if (reservation != null) {
                    // Safely read the IDs as Strings (if missing, skip this document)
                    val campsite_uid = reservation["campsite"] as? String ?: return@forEach
                    val entrant_uid = reservation["entrant"] as? String ?: return@forEach
                    // Look up the actual objects (if not loaded yet, skip this document)
                    val campsite = _campsites[campsite_uid] ?: return@forEach
                    val entrant = _all_users[entrant_uid] ?: return@forEach
                    // Pass the safe, non-null objects into Reservation(...)
                    _reservations[document.id] = Reservation(
                        UID =            document.id,
                        campsite =       campsite,
                        entrant =        entrant,
                        guest_count =    (reservation["guest_count"] as Long).toInt(),
                        // Skip reservations with missing dates.
                        beginning_date = reservation["beginning_date"] as? String ?: return@forEach,
                        end_date = reservation["end_date"] as? String ?: return@forEach,
                        reservation_state = ReservationState.entries.find {
                            it.name == reservation["reservation_state"]
                        } ?: ReservationState.NEW
                    )
                    val loaded = _reservations[document.id]!!
                    // Automatically mark past active stays as COMPLETE so they appear under Past reservations.
                    if (loaded.getState() == "ACTIVE" && loaded.getEndDate() < todayIsoDate()) {
                        loaded.setState(ReservationState.COMPLETE)
                        reservations_ref.document(document.id).update("reservation_state", ReservationState.COMPLETE.name)
                    }
                }
            }
        }
    }

    fun generateNextUid(source_map: Set<String>): String {
        val numeric_ids = source_map.mapNotNull { it.toIntOrNull() }
        return if (numeric_ids.isNotEmpty()) (numeric_ids.max() + 1).toString() else "0"
    }

    fun addReservation(reservation: Reservation): Task<Void> {
        val UID: String = if (reservation.UID.isNotBlank()) reservation.UID else generateNextUid(_reservations.keys)
        val firestore_format = mapOf<String, Any>( // Any type is a little dangerous, requires us to be disciplined in our typing.
            "campsite" to reservation.getCampsite().UID,
            "entrant" to reservation.getEntrant().UID,
            "guest_count" to reservation.getGuestCount(),
            "beginning_date" to reservation.getBeginningDate(),
            "end_date" to reservation.getEndDate(),
            "reservation_state" to reservation.getState())
        return reservations_ref.document(UID).set(firestore_format)
    }

    /**
     * Save a lottery offer for a winning entrant.
     * Prevents duplicate offers.
     *
     * @param lottery The lottery that was drawn.
     * @param entrant The winning entrant.
     * @return The firebase task for saving the offer
     */
    fun saveLotteryOffer(lottery: Lottery, entrant: Entrant): Task<Void> {
        // Create a unique ID for each offer.
        val offerUID = "${lottery.UID}_${entrant.UID}"
        // Store the lottery offer information.
        val offer = mapOf(
            "lottery" to lottery.UID,
            "entrant" to entrant.UID,
            "campsites" to lottery.campsites_list.map { it.UID },
            "status" to "PENDING"
        )

        // Save the offer without replacing an existing offer.
        val ref = lottery_offers_ref.document(offerUID)

        return db.runTransaction<Void> { transaction ->
            if (!transaction.get(ref).exists()) {
                transaction.set(ref, offer)
            }
            null
        }
    }

    /**
     * Draws lottery winners and saves their offers in Firebase
     *
     * @param lottery the lottery to draw winners from
     * @return The combined Firebase task for saving the offers.
     */
    fun drawLotteryAndSaveOffers(lottery: Lottery): Task<Void> {

        // Make sure the lottery has a saved ID.
        require(lottery.UID.isNotBlank())

        // Get the winning entrants.
        val winners = lottery.drawWinners()

        // Save an offer for each winner.
        val tasks = winners.map { entrant ->
            saveLotteryOffer(lottery, entrant)
        }

        return Tasks.whenAll(tasks)
    }

    /**
     * Allows an entrant to decline their pending lottery offer.
     *
     * @param offerUID the unique ID of the lottery offer.
     * @return The Firebase task for updating the offer status.
     */
    fun declineLotteryOffer(offerUID: String): Task<Void> {

        // Get the current entrant's ID.
        val uid = current_user_uid
            ?: return Tasks.forException(
                IllegalStateException("User is not signed in")
            )

        val ref = lottery_offers_ref.document(offerUID)

        return db.runTransaction<Void> { transaction ->

            val offer = transaction.get(ref)

            // Check that the offer belongs to this entrant.
            require(offer.exists())
            require(offer.getString("entrant") == uid)

            // Check that the offer is still pending.
            require(offer.getString("status") == "PENDING")

            // Mark the offer as declined.
            transaction.update(ref, "status", "DECLINED")

            null
        }
    }
    /**
     * Checks all loaded lotteries and automatically draws winners for any lottery whose
     * registration period has ended and has not been drawn yet (US 02.05.01).
     */
    // Name: Devesh Darji
    // The following functions / lines of code were generated / modified by Google Gemini Neon Model.
    // Prompt: "How do I automatically draw lottery winners after registration ends, send win/loss notifications, reserve dates from a won offer, and cancel reservations in FirestoreDriver?" 2026-11-29
    // Auto-draws ended lotteries in a Firestore transaction, saves win/loss notifications, books reservations from pending offers, and handles cancellations.
    private fun checkAndAutoDrawLotteries() {
        if (!_users_loaded || !_campsites_loaded) return
        val today = todayIsoDate()
        _lotteries.values.forEach { lottery ->
            if (!lottery.isDrawn() &&
                lottery.hasRegistrationEnded(today) &&
                lottery.campsites_list.isNotEmpty() &&
                _auto_draw_in_flight.add(lottery.UID)
            ) {
                autoDrawEndedLottery(lottery)
            }
        }
    }

    /**
     * Atomically marks a lottery as drawn in Firestore, saves PENDING offers for winners,
     * and persists win/loss notifications for opted-in entrants (US 02.05.01, US 01.03.01, US 01.03.02).
     *
     * @param lottery The ended lottery to draw.
     */
    private fun autoDrawEndedLottery(lottery: Lottery) {
        val lottery_ref = lotteries_ref.document(lottery.UID)
        // Use a transaction so only one device draws winners if multiple users are online.
        db.runTransaction { transaction ->
            val doc = transaction.get(lottery_ref)
            if (!doc.exists() || doc.getBoolean("drawn") == true) return@runTransaction false
            transaction.update(lottery_ref, "drawn", true)
            true
        }.addOnSuccessListener { should_draw ->
            if (!should_draw) return@addOnSuccessListener

            val pooled = lottery.campsites_list.flatMap { it.waiting_list }.distinctBy { it.UID }
            val winners = lottery.drawWinners()
            val winner_uids = winners.map { it.UID }.toSet()
            val losers = pooled.filter { it.UID !in winner_uids }

            // Create a pending booking offer for every winner.
            winners.forEach { winner -> saveLotteryOffer(lottery, winner) }

            // Persist win and loss notifications using the lottery owner as sender.
            val sender = _all_users[_lottery_owner_uids[lottery.UID] ?: ""] ?: current_user ?: return@addOnSuccessListener
            val first_campsite = lottery.campsites_list.first()
            val site_names = lottery.campsites_list.joinToString(", ") { it.getName() }

            val win_recipients = optedInRecipients(winners)
            if (win_recipients.isNotEmpty()) {
                addNotification(
                    Notification(
                        notification_type = NotificationType.LOTTERY_WIN,
                        sender = sender,
                        campsite = first_campsite,
                        title = "You Won the Lottery!",
                        message = "You were selected for $site_names. Open Lotteries Won in your Profile to book your dates or decline.",
                        _recipients = win_recipients,
                        date_sent = todayIsoDate()
                    )
                )
            }

            val loss_recipients = optedInRecipients(losers)
            if (loss_recipients.isNotEmpty()) {
                addNotification(
                    Notification(
                        notification_type = NotificationType.LOTTERY_LOSS,
                        sender = sender,
                        campsite = first_campsite,
                        title = "Lottery Result",
                        message = "You were not selected in the lottery for $site_names.",
                        _recipients = loss_recipients,
                        date_sent = todayIsoDate()
                    )
                )
            }
        }.addOnFailureListener {
            _auto_draw_in_flight.remove(lottery.UID)
        }
    }

    /**
     * Accepts a pending lottery offer, creates an ACTIVE reservation for the chosen campsite
     * and dates, and sends a confirmation notification (US 01.04.01, US 01.04.02, US 01.05.01).
     *
     * @param offerUID Document ID of the winning lottery offer.
     * @param campsite The chosen campsite from the won lottery.
     * @param beginning_date Start date ("yyyy-MM-dd") inside the campsite's booking period.
     * @param end_date End date ("yyyy-MM-dd") inside the campsite's booking period.
     * @param guest_count Number of guests (1 to max_occupancy).
     * @return Firebase task for completing the reservation.
     */
    fun acceptLotteryOfferAndReserve(
        offerUID: String,
        campsite: Campsite,
        beginning_date: String,
        end_date: String,
        guest_count: Int
    ): Task<Void> {
        val user = current_user
            ?: return Tasks.forException(IllegalStateException("User is not signed in"))
        val offer_ref = lottery_offers_ref.document(offerUID)

        // Atomically mark the offer ACCEPTED so it cannot be booked twice.
        return db.runTransaction { transaction ->
            val offer = transaction.get(offer_ref)
            require(offer.exists()) { "Lottery offer not found." }
            require(offer.getString("entrant") == user.UID) { "Offer does not belong to you." }
            require(offer.getString("status") == "PENDING") { "Offer is no longer pending." }
            val allowed_sites = (offer.get("campsites") as? List<*>)?.map { it.toString() } ?: emptyList()
            require(campsite.UID in allowed_sites) { "Campsite is not part of this lottery." }
            transaction.update(offer_ref, "status", "ACCEPTED")
            null
        }.continueWithTask { task ->
            if (!task.isSuccessful) {
                return@continueWithTask Tasks.forException<Void>(task.exception ?: Exception("Failed to accept offer"))
            }
            val new_uid = generateNextUid(_reservations.keys)
            val reservation = Reservation(
                UID = new_uid,
                campsite = campsite,
                entrant = user,
                guest_count = guest_count,
                beginning_date = beginning_date,
                end_date = end_date,
                reservation_state = ReservationState.ACTIVE
            )
            // Send a reservation confirmation notification if the user has not opted out.
            if (user.getNotificationsEnabled()) {
                val owner = _owners.values.firstOrNull { o -> o.owned_campsites.any { it.UID == campsite.UID } } ?: user
                addNotification(
                    Notification(
                        notification_type = NotificationType.RESERVATION_CONFIRMED,
                        sender = owner,
                        campsite = campsite,
                        title = "Reservation Confirmed",
                        message = "Your stay at ${campsite.getName()} ($beginning_date to $end_date, $guest_count guests) is confirmed.",
                        _recipients = listOf(user),
                        date_sent = todayIsoDate()
                    )
                )
            }
            addReservation(reservation)
        }
    }

    /**
     * Cancels an entrant's active reservation and sends a cancellation confirmation
     * notification (US 01.07.01, US 01.07.02).
     *
     * @param reservation The active reservation to cancel.
     * @return Firebase task for updating the reservation state.
     */
    fun cancelReservation(reservation: Reservation): Task<Void> {
        val user = current_user
            ?: return Tasks.forException(IllegalStateException("User is not signed in"))
        if (reservation.getEntrant().UID != user.UID) {
            return Tasks.forException(IllegalStateException("This reservation does not belong to you."))
        }
        return reservations_ref.document(reservation.UID)
            .update("reservation_state", ReservationState.CANCELLED.name)
            .addOnSuccessListener {
                if (user.getNotificationsEnabled()) {
                    val campsite = reservation.getCampsite()
                    val owner = _owners.values.firstOrNull { o -> o.owned_campsites.any { it.UID == campsite.UID } } ?: user
                    addNotification(
                        Notification(
                            notification_type = NotificationType.CANCELLATION_CONFIRMED,
                            sender = owner,
                            campsite = campsite,
                            title = "Reservation Cancelled",
                            message = "Your reservation at ${campsite.getName()} (${reservation.getBeginningDate()} to ${reservation.getEndDate()}) was cancelled.",
                            _recipients = listOf(user),
                            date_sent = todayIsoDate()
                        )
                    )
                }
            }
    }


    /**
     * US 01.04.03: Decline an unconfirmed reservation.
     * Only the entrant who owns the reservation can decline it.
     */
    fun declineReservation(reservationUID: String): Task<Void> {
        val entrantUID = current_user_uid
            ?: return Tasks.forException(
                IllegalStateException("User is not signed in")
            )

        val ref = reservations_ref.document(reservationUID)

        return db.runTransaction<Void> { transaction ->
            val document = transaction.get(ref)

            require(document.exists()) {
                "Reservation not found"
            }

            require(document.getString("entrant") == entrantUID) {
                "This reservation does not belong to you"
            }

            require(document.getString("reservation_state") == "NEW") {
                "This reservation cannot be declined"
            }

            transaction.update(
                ref,
                "reservation_state",
                ReservationState.CANCELLED.name
            )

            null
        }
    }

    fun deleteReservation(reservation: Reservation): Task<Void> {
        // I think I need to add something here that also removes the object references.
        // This will likely involve invoking reservation.deleteReservation
        reservation.deleteReservation()
        return reservations_ref.document(reservation.UID).delete()
    }

    // The following was written with help from Anthropic, Claude (Claude Code), "Add owner campsite support", 2026-11-05
    /**
     * Picks the UID that the next new campsite should use: one more than the largest
     * campsite UID currently loaded, or "0" if there are none.
     *
     * Call this before creating a new Campsite when you need to know its UID before it is
     * saved (for example, to add it to an owner's list first).
     *
     * @return the next free campsite UID as a String.
     */


    fun addCampsite(campsite: Campsite): Task<Void> {

        // The following was written with help from Anthropic, Claude (Claude Code), "Add owner campsite support", 2026-11-05
        // Use the campsite's own UID if it already has one, otherwise pick the next free UID.
        val UID: String = if (campsite.UID.isNotBlank()) campsite.UID else generateNextUid(_campsites.keys)
        val firestore_format = mutableMapOf<String, Any>(
            "name" to campsite.getName(),
            "location" to campsite.getLocation(),
            "description" to campsite.getDescription(),
            "max_occupancy" to campsite.getMaxOccupancy(),
            "qr_code" to campsite.getQrCode(),
            "price" to campsite.getPrice(),
            "tags" to campsite.tags,
            "booking_period_dates" to campsite.booking_period_dates,
            "ratings" to campsite.ratings.map { (entrant, rating) -> mapOf("UID" to entrant.UID, "score" to rating, "review" to (campsite.reviews[entrant.UID] ?: "")) },
            "average_rating" to campsite.getAvgRating(),
            "waiting_list" to campsite.waiting_list.map { it.UID },
            "waitlist_capacity" to campsite.getWaitlistCapacity(),
            "image_id" to campsite.getImageId() // US 02.01.02, Arham Ahmed
        )
        // Save map coordinates only when set.
        campsite.getLatitude()?.let { firestore_format["latitude"] = it }
        campsite.getLongitude()?.let { firestore_format["longitude"] = it }
        return campsites_ref.document(UID).set(firestore_format)
    }

    /**
     * Reads the latest ratings directly from Firebase.
     * Checks whether the entrant has already rated.
     * Preserves other entrants' ratings and reviews.
     * Recalculates the average rating.
     * Updates only the rating related fields instead of the entire campsite.
     */
    fun submitRating(
        campsiteUID: String, entrantUID: String, score: Float, review: String
    ): Task<Void> {
        val campsiteRef = campsites_ref.document(campsiteUID)
        return db.runTransaction<Void> { transaction ->
            val snapshot = transaction.get(campsiteRef)
            val ratings = (snapshot.get("ratings") as? List<*>)
                .orEmpty().map { it as Map<*, *> }.toMutableList()
            if (ratings.any { it["UID"] == entrantUID }) {
                throw IllegalStateException("You have already rated this campsite.")
            }
            require(score in 1.0f..5.0f)
            ratings.add(
                mapOf("UID" to entrantUID, "score" to score, "review" to review.trim()))
            val average = ratings.map { (it["score"] as Number).toDouble() }.average()
            transaction.update(
                campsiteRef, mapOf("ratings" to ratings,
                    "average_rating" to average.toString()
                )
            )

            null
        }
    }

    // The following was written with help from Anthropic, Claude (Claude Code), "Add owner campsite support", 2026-11-05
    /**
     * Saves changes to a campsite that already exists in Firestore, replacing its stored
     * document with the campsite's current values. The campsite keeps its UID.
     *
     * @param campsite the edited Campsite. Its UID must not be blank.
     * @return the Firestore Task for the save.
     */
    // Name: Devesh Darji
    // The following function / lines of code were generated / modified by Google Gemini Neon Model.
    // Prompt: "How do I save and load campsite map coordinates in Firestore?" 2026-11-28
    // Saves and loads optional latitude and longitude values for each campsite.
    fun updateCampsite(campsite: Campsite): Task<Void> {
        val firestore_format = mutableMapOf<String, Any>(
            "name" to campsite.getName(),
            "location" to campsite.getLocation(),
            "description" to campsite.getDescription(),
            "max_occupancy" to campsite.getMaxOccupancy(),
            "qr_code" to campsite.getQrCode(),
            "price" to campsite.getPrice(),
            "tags" to campsite.tags,
            "booking_period_dates" to campsite.booking_period_dates,
            "ratings" to campsite.ratings.map { (entrant, rating) -> mapOf("UID" to entrant.UID, "score" to rating, "review" to (campsite.reviews[entrant.UID] ?: "")) },
            "average_rating" to campsite.getAvgRating(),
            "waiting_list" to campsite.waiting_list.map { it.UID },
            "waitlist_capacity" to campsite.getWaitlistCapacity(),
            "image_id" to campsite.getImageId() // US 02.01.02, Arham Ahmed
        )
        // Save map coordinates only when set.
        campsite.getLatitude()?.let { firestore_format["latitude"] = it }
        campsite.getLongitude()?.let { firestore_format["longitude"] = it }
        return campsites_ref.document(campsite.UID).set(firestore_format)
    }

    // Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Optional campsite image stored as Base64 in Firestore for US 02.01.02", 2026-11-28
    /**
     * Makes a new, unused document ID in the "images" collection (US 02.01.02).
     *
     * @return the new image document ID.
     */
    fun newImageId(): String {
        return images_ref.document().id
    }

    /**
     * Saves a campsite photo as its own document in the "images" collection (US 02.01.02).
     * The photo is also kept in images so it shows straight away.
     *
     * @param image_id the document ID to save under (from newImageId).
     * @param base64 the photo as Base64 JPEG text. Must fit in a Firestore document (see fitsInImageDoc).
     * @param campsite_uid the UID of the campsite the photo belongs to.
     * @return the Firestore Task for the save.
     */
    fun saveImage(image_id: String, base64: String, campsite_uid: String): Task<Void> {
        base64ToImageBitmap(base64)?.let { _images[image_id] = it }
        _image_requests.add(image_id)
        val firestore_format = mapOf<String, Any>(
            "data" to base64,
            "campsite" to campsite_uid,
            "uploaded_by" to (current_user_uid ?: ""))
        return images_ref.document(image_id).set(firestore_format)
    }

    /**
     * Deletes a campsite photo document from the "images" collection (US 02.01.02, US 02.01.03).
     *
     * @param image_id the image document ID.
     * @return the Firestore Task for the delete.
     */
    fun deleteImage(image_id: String): Task<Void> {
        _images.remove(image_id)
        _image_requests.remove(image_id)
        return images_ref.document(image_id).delete()
    }

    /**
     * Starts fetching a campsite photo if it has not been fetched yet. When it arrives it is put in
     * images, which makes any screen showing it redraw. Does nothing for a blank ID.
     *
     * @param image_id the image document ID (Campsite.getImageId()).
     */
    fun loadImage(image_id: String) {
        if (image_id.isBlank() || !_image_requests.add(image_id)) return
        images_ref.document(image_id).get()
            .addOnSuccessListener { document ->
                val bitmap = document.getString("data")?.let { base64ToImageBitmap(it) }
                if (bitmap != null) _images[image_id] = bitmap
            }
            // Let a later screen try again if the fetch failed (e.g. no connection).
            .addOnFailureListener { _image_requests.remove(image_id) }
    }

    // Name: Devesh Darji
    // The following function / lines of code were generated / modified by Google Gemini Neon Model.
    // Prompt: "How do I clean up owner references when deleting a campsite and route all user save/delete methods to the unified users collection?" 2026-11-22
    // Updated deleteCampsite to remove deleted UIDs from owners, added saveUser() to persist all role flags to users_ref, and made generateNextUid() ignore non-numeric Auth UIDs.
    fun deleteCampsite(campsite: Campsite): Task<Void> {
        campsite.clearReservations()
        _all_users.values.forEach { user ->
            if (user.owned_campsites.any { it.UID == campsite.UID }) {
                user.removeCampsite(campsite)
                saveUser(user)
            }
        }
        // Name: Arham Ahmed. Written with help from Anthropic, Claude (Claude Code), "Optional campsite image stored as Base64 in Firestore for US 02.01.02", 2026-11-28
        // Also delete the campsite's photo document so it is not left behind (US 02.01.02).
        if (campsite.getImageId().isNotBlank()) deleteImage(campsite.getImageId())
        return campsites_ref.document(campsite.UID).delete()
    }

    private fun saveUser(user: Entrant): Task<Void> {
        val uid = if (user.UID.isNotBlank()) user.UID else generateNextUid(_all_users.keys)
        val owned_uids = if (user is CampsiteOwner) user.owned_campsites.map { it.UID } else emptyList()
        val firestore_format = mapOf<String, Any>(
            "name" to user.getName(),
            "email" to user.getEmail(),
            "phone_number" to user.getPhoneNumber(),
            "role" to user.getRole(),
            "notifications" to user.notifications.map { it.UID },
            "owned_campsites" to owned_uids,
            "notifications_enabled" to user.getNotificationsEnabled()
        )
        return users_ref.document(uid).set(firestore_format)
    }

    // The functions below were written with help from Anthropic, Claude, "Save and load notifications in Firestore", 2026-11-25
    /**
     * Turns the stored notification documents into Notification objects. Called whenever users,
     * campsites or notifications change, because a notification needs its sender, campsite and
     * recipients to be loaded first. Notifications whose sender or campsite no longer exists are skipped.
     */
    private fun rebuildNotifications() {
        _notifications.clear()
        _notification_docs.forEach { (uid, data) ->
            val sender = _all_users[data["sender"] as? String ?: ""] ?: return@forEach
            val campsite = _campsites[data["campsite"] as? String ?: ""] ?: return@forEach
            val recipients = (data["recipients"] as? List<*>)
                ?.mapNotNull { (it as? String)?.let { recipient_uid -> _all_users[recipient_uid] } } ?: emptyList()
            val type = try {
                NotificationType.valueOf(data["type"] as? String ?: "")
            } catch (e: IllegalArgumentException) {
                NotificationType.OWNER_MESSAGE
            }
            _notifications[uid] = Notification(
                UID = uid,
                notification_type = type,
                sender = sender,
                campsite = campsite,
                title = data["title"] as? String ?: "",
                message = data["message"] as? String ?: "",
                _recipients = recipients,
                date_sent = data["date_sent"] as? String ?: ""
            )
        }
    }

    /**
     * Saves a notification to Firestore (US 02.10.01). Recipients, sender and campsite are stored by UID.
     *
     * @param notification the Notification to save.
     * @return the Firestore Task for the save.
     */
    fun addNotification(notification: Notification): Task<Void> {
        val UID: String = if (notification.UID.isNotBlank()) notification.UID else generateNextUid(_notification_docs.keys)
        val firestore_format = mapOf<String, Any>(
            "type" to notification.getNotificationType().name,
            "sender" to notification.getSender().UID,
            "campsite" to notification.getCampsite().UID,
            "title" to notification.getTitle(),
            "message" to notification.getMessage(),
            "recipients" to notification.recipients.map { it.UID },
            "date_sent" to notification.getDateSent())
        // Cache locally so back-to-back notifications (e.g. win + loss) get distinct UIDs.
        _notification_docs[UID] = firestore_format
        return notifications_ref.document(UID).set(firestore_format)
    }

    /**
     * Returns the notifications a user received, newest first (US 01.03.01, US 01.03.02).
     *
     * @param uid the user's UID.
     * @return the notifications that list this user as a recipient.
     */
    fun getNotificationsFor(uid: String): List<Notification> {
        return _notifications.values
            .filter { notification -> notification.recipients.any { it.UID == uid } }
            .sortedByDescending { it.UID.toIntOrNull() ?: 0 }
    }

    /**
     * Returns the notifications a campsite owner sent, newest first (US 02.10.02).
     *
     * @param uid the owner's UID.
     * @return the notifications this user sent.
     */
    fun getNotificationsSentBy(uid: String): List<Notification> {
        return _notifications.values
            .filter { it.getSender().UID == uid }
            .sortedByDescending { it.UID.toIntOrNull() ?: 0 }
    }

    // Name: Arham Ahmed
    // The lottery functions below were written with help from Anthropic, Claude (Claude Code), "Save and load owner lottery listings in Firestore", 2026-11-26
    /**
     * Turns the stored lottery documents into Lottery objects. Called whenever lotteries or
     * campsites change, because a lottery needs its campsites to be loaded first. Campsite UIDs
     * that no longer exist (for example, a deleted campsite) are skipped.
     */
    private fun rebuildLotteries() {
        _lotteries.clear()
        _lottery_owner_uids.clear()
        _lottery_docs.forEach { (uid, data) ->
            val lottery = Lottery(
                UID = uid,
                capacity = (data["capacity"] as? Number)?.toInt() ?: 0,
                start_time = data["start_time"] as? String ?: "",
                end_time = data["end_time"] as? String ?: "",
                hasDrawn = data["drawn"] as? Boolean ?: false
            )
            (data["campsites"] as? List<*>)
                ?.mapNotNull { (it as? String)?.let { campsite_uid -> _campsites[campsite_uid] } }
                ?.forEach { lottery.addCampsite(it) }
            _lotteries[uid] = lottery
            _lottery_owner_uids[uid] = data["owner"] as? String ?: ""
        }
        checkAndAutoDrawLotteries()
    }

    /**
     * Converts a lottery into the map stored in Firestore. Campsites and the owner are stored by UID.
     *
     * @param lottery the Lottery to convert.
     * @param owner_uid the UID of the campsite owner who created the lottery.
     * @return the Firestore form of the lottery.
     */
    private fun lotteryToFirestore(lottery: Lottery, owner_uid: String): Map<String, Any> {
        return mapOf(
            "campsites" to lottery.campsites_list.map { it.UID },
            "capacity" to lottery.getCapacity(),
            "start_time" to lottery.getStartTime(),
            "end_time" to lottery.getEndTime(),
            "owner" to owner_uid,
            "drawn" to lottery.isDrawn(),
        )
    }

    /**
     * Saves a new lottery listing to Firestore (US 02.04.01, US 02.04.02, US 02.04.03). If the
     * lottery has no UID yet, the next free numeric UID is used.
     *
     * @param lottery the Lottery to save.
     * @param owner_uid the UID of the campsite owner who is listing the lottery.
     * @return the Firestore Task for the save.
     */
    fun addLottery(lottery: Lottery, owner_uid: String): Task<Void> {
        val UID: String = if (lottery.UID.isNotBlank()) lottery.UID else generateNextUid(_lottery_docs.keys)
        return lotteries_ref.document(UID).set(lotteryToFirestore(lottery, owner_uid))
    }

    /**
     * Saves changes to a lottery listing that already exists in Firestore (US 02.04.06),
     * replacing its stored document. The lottery keeps its UID.
     *
     * @param lottery the edited Lottery. Its UID must not be blank.
     * @param owner_uid the UID of the campsite owner who owns the lottery.
     * @return the Firestore Task for the save.
     */
    fun updateLottery(lottery: Lottery, owner_uid: String): Task<Void> {
        return lotteries_ref.document(lottery.UID).set(lotteryToFirestore(lottery, owner_uid))
    }

    /**
     * Deletes a lottery listing from Firestore. The campsites in it are not changed.
     *
     * @param lottery the Lottery to delete.
     * @return the Firestore Task for the delete.
     */
    fun deleteLottery(lottery: Lottery): Task<Void> {
        return lotteries_ref.document(lottery.UID).delete()
    }

    /**
     * Returns the lotteries a campsite owner listed, newest first.
     *
     * @param uid the owner's UID, or null if nobody is signed in.
     * @return the lotteries owned by this user, or an empty list.
     */
    fun getLotteriesOwnedBy(uid: String?): List<Lottery> {
        if (uid == null) return emptyList()
        return _lotteries.values
            .filter { _lottery_owner_uids[it.UID] == uid }
            .sortedByDescending { it.UID.toIntOrNull() ?: 0 }
    }

    fun updateUserRole(user: Entrant, new_role: Role): Task<Void> {
        user.role = new_role
        return saveUser(user)
    }

    fun addEntrant(entrant: Entrant): Task<Void> {
        return saveUser(entrant)
    }

    fun deleteEntrant(entrant: Entrant): Task<Void> {
        entrant.clearReservations()
        return users_ref.document(entrant.UID).delete()
    }

    fun addOwner(owner: CampsiteOwner): Task<Void> {
        return saveUser(owner)
    }

    fun updateOwner(owner: CampsiteOwner): Task<Void> {
        return saveUser(owner)
    }

    fun deleteOwner(owner: CampsiteOwner): Task<Void> {
        owner.clearReservations()
        return users_ref.document(owner.UID).delete()
    }

    fun addAdmin(admin: Admin): Task<Void> {
        return saveUser(admin)
    }

    fun deleteAdmin(admin: Admin): Task<Void> {
        admin.clearReservations()
        return users_ref.document(admin.UID).delete()
    }
}