package com.example.ui.screens

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.MenuAnchorType
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.example.model.Department
import com.example.model.LeaveCategory
import com.example.model.ShiftType
import com.example.model.StaffDirectoryMember
import com.example.model.UserRole

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StaffEditorDialog(
    existing: StaffDirectoryMember?,
    departments: List<Department>,
    onSave: (String, String, UserRole, Department, String) -> Unit,
    onDismiss: () -> Unit
) {
    var displayName by remember { mutableStateOf(existing?.displayName.orEmpty()) }
    var employeeCode by remember { mutableStateOf(existing?.employeeCode.orEmpty()) }
    var title by remember { mutableStateOf(existing?.title ?: "Registered Nurse") }
    var role by remember { mutableStateOf(existing?.roleEnum ?: UserRole.NURSE) }
    var roleExpanded by remember { mutableStateOf(false) }
    val defaultDept = departments.firstOrNull { it.id == existing?.departmentId }
        ?: departments.firstOrNull()
        ?: Department(id = "dept_icu", name = "ICU", code = "ICU")
    var selectedDept by remember { mutableStateOf(defaultDept) }
    var deptExpanded by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (existing == null) "Add Staff Member" else "Edit Staff Member") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = displayName, onValueChange = { displayName = it }, label = { Text("Full Name") })
                OutlinedTextField(value = employeeCode, onValueChange = { employeeCode = it }, label = { Text("Employee Code") })
                OutlinedTextField(value = title, onValueChange = { title = it }, label = { Text("Clinical Title") })

                ExposedDropdownMenuBox(expanded = roleExpanded, onExpandedChange = { roleExpanded = it }) {
                    OutlinedTextField(
                        value = role.label,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Role") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(roleExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = roleExpanded, onDismissRequest = { roleExpanded = false }) {
                        UserRole.entries.forEach { r ->
                            DropdownMenuItem(text = { Text(r.label) }, onClick = { role = r; roleExpanded = false })
                        }
                    }
                }

                ExposedDropdownMenuBox(expanded = deptExpanded, onExpandedChange = { deptExpanded = it }) {
                    OutlinedTextField(
                        value = selectedDept.name,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Department") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(deptExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = deptExpanded, onDismissRequest = { deptExpanded = false }) {
                        departments.forEach { d ->
                            DropdownMenuItem(text = { Text(d.name) }, onClick = { selectedDept = d; deptExpanded = false })
                        }
                    }
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(displayName.trim(), employeeCode.trim(), role, selectedDept, title.trim()) },
                enabled = displayName.isNotBlank() && employeeCode.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ShiftCodeDialog(
    onSave: (String, String, ShiftType, String, String, Double) -> Unit,
    onDismiss: () -> Unit
) {
    var code by remember { mutableStateOf("") }
    var label by remember { mutableStateOf("") }
    var category by remember { mutableStateOf(ShiftType.MORNING) }
    var catExpanded by remember { mutableStateOf(false) }
    var start by remember { mutableStateOf("07:00") }
    var end by remember { mutableStateOf("15:00") }
    var hours by remember { mutableStateOf("8.0") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Configure Shift Code") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Hospital Code (e.g., M1, N12)") })
                OutlinedTextField(value = label, onValueChange = { label = it }, label = { Text("Display Name") })
                ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = it }) {
                    OutlinedTextField(
                        value = category.displayLabel,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Shift Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(catExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                        ShiftType.entries.forEach { st ->
                            DropdownMenuItem(text = { Text(st.displayLabel) }, onClick = {
                                category = st
                                start = st.defaultStart
                                end = st.defaultEnd
                                hours = st.defaultHours.toString()
                                catExpanded = false
                            })
                        }
                    }
                }
                OutlinedTextField(value = start, onValueChange = { start = it }, label = { Text("Start Time (HH:mm)") })
                OutlinedTextField(value = end, onValueChange = { end = it }, label = { Text("End Time (HH:mm)") })
                OutlinedTextField(value = hours, onValueChange = { hours = it }, label = { Text("Duration Hours") })
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(code.trim().uppercase(), label.trim(), category, start.trim(), end.trim(), hours.toDoubleOrNull() ?: 8.0) },
                enabled = code.isNotBlank() && label.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
fun LeaveCategoryDialog(
    onSave: (String, String, Double, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var code by remember { mutableStateOf("") }
    var name by remember { mutableStateOf("") }
    var allocation by remember { mutableStateOf("14.0") }
    var paid by remember { mutableStateOf(true) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Add Leave Category") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(value = code, onValueChange = { code = it }, label = { Text("Code (e.g., SL, ML)") })
                OutlinedTextField(value = name, onValueChange = { name = it }, label = { Text("Category Name") })
                OutlinedTextField(value = allocation, onValueChange = { allocation = it }, label = { Text("Annual Allocation (Days)") })
                Row(
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text("Paid Leave", style = MaterialTheme.typography.bodyMedium)
                    Switch(checked = paid, onCheckedChange = { paid = it })
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onSave(code.trim().uppercase(), name.trim(), allocation.toDoubleOrNull() ?: 0.0, paid) },
                enabled = code.isNotBlank() && name.isNotBlank()
            ) { Text("Save") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdjustLeaveBalanceDialog(
    staffList: List<StaffDirectoryMember>,
    categories: List<LeaveCategory>,
    onSave: (StaffDirectoryMember, LeaveCategory, Double, Double, Double, Double) -> Unit,
    onDismiss: () -> Unit
) {
    var selectedNurse by remember { mutableStateOf(staffList.first()) }
    var nurseExpanded by remember { mutableStateOf(false) }
    var selectedCat by remember { mutableStateOf(categories.first()) }
    var catExpanded by remember { mutableStateOf(false) }
    var opening by remember { mutableStateOf(selectedCat.defaultAnnualAllocation.toString()) }
    var earned by remember { mutableStateOf("0.0") }
    var used by remember { mutableStateOf("0.0") }
    var adjustments by remember { mutableStateOf("0.0") }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Update Leave Balance Ledger") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.verticalScroll(rememberScrollState())) {
                ExposedDropdownMenuBox(expanded = nurseExpanded, onExpandedChange = { nurseExpanded = it }) {
                    OutlinedTextField(
                        value = selectedNurse.displayName,
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Staff Member") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(nurseExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = nurseExpanded, onDismissRequest = { nurseExpanded = false }) {
                        staffList.forEach { n ->
                            DropdownMenuItem(text = { Text(n.displayName) }, onClick = { selectedNurse = n; nurseExpanded = false })
                        }
                    }
                }
                ExposedDropdownMenuBox(expanded = catExpanded, onExpandedChange = { catExpanded = it }) {
                    OutlinedTextField(
                        value = "${selectedCat.name} (${selectedCat.code})",
                        onValueChange = {},
                        readOnly = true,
                        label = { Text("Category") },
                        trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(catExpanded) },
                        modifier = Modifier.menuAnchor(MenuAnchorType.PrimaryNotEditable).fillMaxWidth()
                    )
                    ExposedDropdownMenu(expanded = catExpanded, onDismissRequest = { catExpanded = false }) {
                        categories.forEach { c ->
                            DropdownMenuItem(text = { Text("${c.name} (${c.code})") }, onClick = { selectedCat = c; catExpanded = false })
                        }
                    }
                }
                OutlinedTextField(value = opening, onValueChange = { opening = it }, label = { Text("Opening Balance") })
                OutlinedTextField(value = earned, onValueChange = { earned = it }, label = { Text("Earned") })
                OutlinedTextField(value = used, onValueChange = { used = it }, label = { Text("Used") })
                OutlinedTextField(value = adjustments, onValueChange = { adjustments = it }, label = { Text("Manual Adjustments (+/-)") })
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    onSave(
                        selectedNurse,
                        selectedCat,
                        opening.toDoubleOrNull() ?: 0.0,
                        earned.toDoubleOrNull() ?: 0.0,
                        used.toDoubleOrNull() ?: 0.0,
                        adjustments.toDoubleOrNull() ?: 0.0
                    )
                }
            ) { Text("Update Ledger") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
