@file:OptIn(ExperimentalMaterial3Api::class)

package com.example.ui.screens

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.example.data.remote.Announcement
import com.example.data.remote.CopReport
import com.example.data.remote.Live
import com.example.data.remote.PaymentMethod
import com.example.data.remote.StaffApplication
import com.example.data.remote.StaffMember
import com.example.data.remote.TopUpOrder
import com.example.ui.RaabtaViewModel

private const val HOUR_MS = 60L * 60L * 1000L

/** Online lists used by the Owner panel; only the open tab is listened to. */
class AdminData(
    val reports: Live<List<CopReport>>,
    val staff: Live<List<StaffMember>>,
    val applications: Live<List<StaffApplication>>,
    val orders: Live<List<TopUpOrder>>,
    val methods: Live<List<PaymentMethod>>,
    val announcements: Live<List<Announcement>>
)

@Composable
fun rememberAdminData(tab: Int): AdminData {
    val viewModel = LocalAppViewModel.current
    return AdminData(
        reports = if (tab == 1) rememberLive("reports") { viewModel.community.observeReports() } else Live(),
        staff = if (tab == 2) rememberLive("staff") { viewModel.community.observeStaff() } else Live(),
        applications = if (tab == 2) {
            rememberLive("applications") { viewModel.community.observeApplications() }
        } else Live(),
        orders = if (tab == 3) rememberLive("orders") { viewModel.community.observePendingTopUps() } else Live(),
        methods = if (tab == 3) {
            rememberLive("methods") { viewModel.community.observePaymentMethods() }
        } else Live(),
        announcements = if (tab == 4) {
            rememberLive("announcements") { viewModel.community.observeAnnouncements(20) }
        } else Live()
    )
}

fun LazyListScope.reportSection(
    viewModel: RaabtaViewModel,
    data: AdminData,
    onOpenProfile: (String, String) -> Unit
) {
    liveStatus(data.reports, "No reports")
    items(data.reports.data.orEmpty(), key = { it.id }) { report ->
        SectionCard {
            Text(
                "${report.targetName}  (ID: ${report.targetUserId.ifBlank { report.targetUid }})",
                style = MaterialTheme.typography.titleMedium
            )
            Text(report.reason)
            Text(
                "Cop: ${report.copName} • ${formatDateTime(report.createdAt)}",
                style = MaterialTheme.typography.labelSmall
            )
            OutlinedButton(
                onClick = { onOpenProfile(report.targetUid, report.targetName) },
                modifier = Modifier.fillMaxWidth()
            ) { Text("View profile") }
            Text("Ban from all chat:", style = MaterialTheme.typography.labelLarge)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf("24 hours" to 24L, "7 days" to 168L, "Forever" to 876_000L).forEach { (label, hours) ->
                    FilledTonalButton(onClick = {
                        viewModel.runAction("${report.targetName} has been banned") { me ->
                            viewModel.community.ownerBan(report.targetUid, me, hours * HOUR_MS).also {
                                viewModel.admin.record(
                                    me, viewModel.currentUser.value?.name.orEmpty(), "Ban (report)",
                                    report.targetUid, report.targetName, label
                                )
                            }
                        }
                    }) { Text(label) }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                TextButton(onClick = {
                    viewModel.runAction("Ban removed") { me ->
                        viewModel.community.unban(report.targetUid).also {
                            viewModel.admin.record(
                                me, viewModel.currentUser.value?.name.orEmpty(), "Unban",
                                report.targetUid, report.targetName, ""
                            )
                        }
                    }
                }) { Text("Unban") }
                TextButton(onClick = {
                    viewModel.runAction("Report closed") { viewModel.community.deleteReport(report.id) }
                }) { Text("Close report") }
            }
        }
    }
}

fun LazyListScope.staffSection(
    viewModel: RaabtaViewModel,
    data: AdminData,
    onOpenProfile: (String, String) -> Unit
) {
    item {
        Text(
            "To appoint someone, open their profile from App Users, a group or search, " +
                "or approve an application below.",
            style = MaterialTheme.typography.bodySmall
        )
    }
    item { Text("Applications", style = MaterialTheme.typography.titleMedium) }
    liveStatus(data.applications, "No applications")
    items(data.applications.data.orEmpty(), key = { "apply_${it.uid}" }) { form ->
        SectionCard {
            Text("${form.name} → ${form.role.title}", style = MaterialTheme.typography.titleSmall)
            if (form.userId.isNotBlank()) Text("ID: ${form.userId}")
            if (form.note.isNotBlank()) Text(form.note)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    viewModel.runAction("${form.name} has been appointed") {
                        viewModel.community.appoint(form.uid, form.name, form.role)
                    }
                }) { Text("Appoint") }
                TextButton(onClick = {
                    viewModel.runAction("Application reject") {
                        viewModel.community.rejectApplication(form.uid)
                    }
                }) { Text("Reject") }
                TextButton(onClick = { onOpenProfile(form.uid, form.name) }) { Text("Profile") }
            }
        }
    }
    item { Text("Current Staff", style = MaterialTheme.typography.titleMedium) }
    liveStatus(data.staff, "No staff yet")
    items(data.staff.data.orEmpty(), key = { "staff_${it.uid}" }) { person ->
        PersonRow(person.name, person.role.title, onClick = { onOpenProfile(person.uid, person.name) }) {
            TextButton(onClick = {
                viewModel.runAction("Removed from staff") { viewModel.community.dismiss(person.uid) }
            }) { Text("Remove") }
        }
    }
}

fun LazyListScope.topUpSection(viewModel: RaabtaViewModel, data: AdminData) {
    item { Text("Pending orders", style = MaterialTheme.typography.titleMedium) }
    liveStatus(data.orders, "No pending orders")
    items(data.orders.data.orEmpty(), key = { "order_${it.id}" }) { order ->
        SectionCard {
            Text("${order.name}: ${order.coins} coins", style = MaterialTheme.typography.titleSmall)
            Text("${order.amountPkr} PKR • ${order.method} • Ref: ${order.reference}")
            Text(formatDateTime(order.createdAt), style = MaterialTheme.typography.labelSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Button(onClick = {
                    viewModel.runAction("Approved and coins given") { me ->
                        viewModel.community.reviewTopUp(order.id, true).also {
                            viewModel.admin.record(
                                me, viewModel.currentUser.value?.name.orEmpty(), "Top-up approved",
                                "", order.name, "${order.coins} coins, ${order.amountPkr} PKR, ${order.method}"
                            )
                        }
                    }
                }) { Text("Approve") }
                TextButton(onClick = {
                    viewModel.runAction("Order reject") { me ->
                        viewModel.community.reviewTopUp(order.id, false).also {
                            viewModel.admin.record(
                                me, viewModel.currentUser.value?.name.orEmpty(), "Top-up rejected",
                                "", order.name, "${order.coins} coins, ${order.amountPkr} PKR"
                            )
                        }
                    }
                }) { Text("Reject") }
            }
        }
    }
    item { Text("Payment methods", style = MaterialTheme.typography.titleMedium) }
    item { AddPaymentMethod() }
    liveStatus(data.methods, "No methods yet")
    items(data.methods.data.orEmpty(), key = { "method_${it.id}" }) { method ->
        SectionCard {
            Text(method.name, style = MaterialTheme.typography.titleSmall)
            Text("${method.account} ${method.holder}")
            TextButton(onClick = {
                viewModel.runAction("Method removed") {
                    viewModel.community.deletePaymentMethod(method.id)
                }
            }) { Text("Delete") }
        }
    }
}

@Composable
private fun AddPaymentMethod() {
    val viewModel = LocalAppViewModel.current
    var name by remember { mutableStateOf("") }
    var account by remember { mutableStateOf("") }
    var holder by remember { mutableStateOf("") }
    var instructions by remember { mutableStateOf("") }
    var minimum by remember { mutableStateOf("1") }
    SectionCard {
        AdminField("Method (e.g. JazzCash, EasyPaisa, USDT)", name) { name = it }
        AdminField("Account number / wallet address", account) { account = it }
        AdminField("Account name", holder) { holder = it }
        AdminField("Instructions (optional)", instructions) { instructions = it }
        OutlinedTextField(
            value = minimum,
            onValueChange = { text -> minimum = text.filter { it.isDigit() }.take(6) },
            label = { Text("Minimum coins") },
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            singleLine = true,
            modifier = Modifier.fillMaxWidth()
        )
        Button(
            onClick = {
                val method = PaymentMethod(
                    "", name, account, holder, instructions, minimum.toLongOrNull() ?: 1L
                )
                viewModel.runAction("Payment method added") {
                    viewModel.community.addPaymentMethod(method).onSuccess {
                        name = ""
                        account = ""
                        holder = ""
                        instructions = ""
                    }
                }
            },
            enabled = name.isNotBlank() && account.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Add Method") }
    }
}

@Composable
private fun AdminField(label: String, value: String, onChange: (String) -> Unit) {
    OutlinedTextField(
        value = value,
        onValueChange = onChange,
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth()
    )
}

fun LazyListScope.messageSection(viewModel: RaabtaViewModel, data: AdminData) {
    item { ComposeAnnouncement() }
    item {
        Text(
            "This message arrives as a notification on phones where the app is open or running in the background. " +
                "Other users get it when they open the app. To notify a closed app at once, send it from " +
                "Firebase Console → Messaging.",
            style = MaterialTheme.typography.bodySmall
        )
    }
    liveStatus(data.announcements, "No messages yet")
    items(data.announcements.data.orEmpty(), key = { "note_${it.id}" }) { note ->
        SectionCard {
            Text(note.title, style = MaterialTheme.typography.titleSmall)
            Text(note.text)
            TextButton(onClick = {
                viewModel.runAction("Message delete") { viewModel.community.deleteAnnouncement(note.id) }
            }) { Text("Delete") }
        }
    }
}

@Composable
private fun ComposeAnnouncement() {
    val viewModel = LocalAppViewModel.current
    var title by remember { mutableStateOf("") }
    var text by remember { mutableStateOf("") }
    SectionCard {
        AdminField("Title", title) { title = it.take(80) }
        AdminField("Message", text) { text = it.take(1000) }
        Button(
            onClick = {
                val a = title
                val b = text
                viewModel.runAction("Message sent to all users") {
                    viewModel.community.announce(a, b).onSuccess {
                        title = ""
                        text = ""
                    }
                }
            },
            enabled = title.isNotBlank() && text.isNotBlank(),
            modifier = Modifier.fillMaxWidth()
        ) { Text("Send to everyone") }
    }
}
